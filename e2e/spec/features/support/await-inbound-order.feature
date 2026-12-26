@ignore
Feature: 等待入庫單到達指定狀態

  Scenario:
    Given url inboundUrl
    And path 'inbound-orders', inboundOrderId
    And retry until response.status == expected
    When method get
    Then status 200
