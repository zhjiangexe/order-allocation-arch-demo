@ignore
Feature: 找出一個商品正在等複查的那一格

  Scenario:
    Given url inventoryUrl
    And path 'recounts'
    And param facilityId = facilityId
    And retry until response.some(x => x.sku == sku && x.closedAt == null)
    When method get
    Then status 200
    * def recount = response.filter(x => x.sku == sku && x.closedAt == null)[0]
