package com.fit.apims.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;

import com.fit.apims.config.DoeApiProperties;
import com.fit.apims.model.AirQualityReading;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

class DoeApimsServiceTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void mapsDoeAttributesIntoReadingAndPreservesMalaysiaWallClockTime() throws Exception {
        JsonNode attributes = objectMapper.readTree("""
                {
                  "STATION_ID": "CA01R",
                  "DATETIME": 1778270400000,
                  "API": 37,
                  "CLASS": "Good",
                  "STATE_NAME": "Perlis",
                  "REGION_NAME": "Northern",
                  "STATION_LOCATION": "Kangar, PERLIS",
                  "LONGITUDE": 100.210937,
                  "LATITUDE": 6.429928,
                  "PLACE": "Institut Latihan Perindustrian (Kangar)",
                  "STATION_CATEGORY": "Sub Urban",
                  "PARAM_SELECTED": "PM2.5"
                }
                """);

        DoeApimsService service = new DoeApimsService(
                RestClient.create(),
                new DoeApiProperties("https://example.invalid", Duration.ofMinutes(5)));

        AirQualityReading reading = service.mapReading(attributes);

        assertThat(reading.stationId()).isEqualTo("CA01R");
        assertThat(reading.api()).isEqualTo(37);
        assertThat(reading.status()).isEqualTo("Good");
        assertThat(reading.state()).isEqualTo("Perlis");
        assertThat(reading.pollutant()).isEqualTo("PM2.5");
        assertThat(reading.latitude()).isEqualTo(6.429928);
        assertThat(reading.longitude()).isEqualTo(100.210937);
        assertThat(reading.readingTime().getOffset()).isEqualTo(ZoneOffset.ofHours(8));
        assertThat(reading.readingTime()).isInstanceOf(OffsetDateTime.class);
    }
    @Test
    void parsesNewPortalResponseIncludingUnavailableReadings() throws Exception {
        JsonNode root = objectMapper.readTree("""
                {"data":[
                  {"STATION_ID":"CA01R","STATE_NAME":"Perlis","STATION_LOCATION":"Kangar, PERLIS",
                   "API":23,"CLASS":"Good","LATITUDE":6.429928,"LONGITUDE":100.210937,
                   "PARAM_SYMBOL":"**","RECORD_DT":"2026-12-01T17:00:00"},
                  {"STATION_ID":"CA51S","STATE_NAME":"Sabah","STATION_LOCATION":"Kimanis, SABAH",
                   "API":null,"CLASS":"N/A","PARAM_SYMBOL":"N/A","RECORD_DT":"2026-12-01T17:00:00"}
                ]}
                """);
        DoeApimsService service = new DoeApimsService(
                RestClient.create(),
                new DoeApiProperties("https://example.invalid", Duration.ofMinutes(5)));
        var readings = service.parseReadings(root);
        assertThat(readings).hasSize(2);
        AirQualityReading first = readings.get(0);
        assertThat(first.stationId()).isEqualTo("CA01R");
        assertThat(first.api()).isEqualTo(23);
        assertThat(first.readingTime()).isEqualTo(OffsetDateTime.parse("2026-12-01T17:00:00+08:00"));
        assertThat(first.pollutant()).isEqualTo("**");
        assertThat(first.region()).isNull();
        assertThat(readings.get(1).api()).isNull();
        assertThat(readings.get(1).status()).isEqualTo("N/A");
    }

    @Test
    void rejectsUnexpectedResponseShape() throws Exception {
        DoeApimsService service = new DoeApimsService(
                RestClient.create(),
                new DoeApiProperties("https://example.invalid", Duration.ofMinutes(5)));
        JsonNode root = objectMapper.readTree("{}");
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> service.parseReadings(root))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("missing data array");
    }
}
