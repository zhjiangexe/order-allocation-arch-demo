@ignore
Feature: 驗證測試 SKU 已答應與還能答應的數量

  Scenario:
    Given url inventoryUrl
    And path 'committable-stock'
    And param ownerId = ownerId
    And param facilityId = facilityId
    And retry until responseStatus == 200 && response.some(x => x.sku == sku && x.reservedWithoutLocation == reservedWithoutLocation && x.committableQuantity == committable)
    When method get
    Then status 200
