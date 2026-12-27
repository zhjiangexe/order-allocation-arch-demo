@ignore
Feature: 確認本次上架

  Scenario:
    # 入庫日與效期和 fixture 的空批次相同，庫存因此只有一批，可以直接核對總數。
    # 沒有效期的商品由情境傳入 noExpiryDate: true。
    * def expiryDate = karate.get('noExpiryDate') ? null : '2099-12-31'
    Given url inboundUrl
    And path 'inbound-orders', inboundOrderId, 'arrivals', arrivalId, 'putaways'
    And request { putawayId: '#(putawayId)', skuCode: '#(sku)', locationId: '#(locationId)', inDate: '2026-01-01', expiryDate: '#(expiryDate)', quantity: '#(quantity)', overageReason: '#(overageReason)' }
    When method post
    Then assert responseStatus == expectedStatus
