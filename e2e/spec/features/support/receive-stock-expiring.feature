@ignore
Feature: 收一批指定效期的貨

  Scenario:
    Given url inventoryUrl
    And path 'stock-receipts'
    And request { receiptId: '#(newId())', ownerId: '#(ownerId)', facilityId: '#(facilityId)', locationId: '#(locationId)', sku: '#(sku)', inDate: '2026-08-24', expiryDate: '#(expiryDate)', quantity: '#(quantity)' }
    When method post
    Then status 200
