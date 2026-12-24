package com.flowzati.archone.architecture.fixture.violation.usecasejdbc.application.usecase;

/** Usecase 直接用 JDBC，繞過 application.store。 */
public class ShipShipmentUsecase {
    private final org.springframework.jdbc.core.JdbcTemplate jdbcTemplate;

    public ShipShipmentUsecase(org.springframework.jdbc.core.JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }
}
