@ignore
Feature: 把一筆找到的貨全部放回指定的儲位

  Scenario:
    Given url outboundUrl
    And path 'putback-works', putbackWorkId, 'putbacks'
    And request { putbackId: '#(newId())', pickTaskId: '#(pickTaskId)', locationId: '#(sourceLocationId)', scannedSkuCode: '#(skuCode)', quantity: '#(pickedQuantity)' }
    When method post
    Then status 200
