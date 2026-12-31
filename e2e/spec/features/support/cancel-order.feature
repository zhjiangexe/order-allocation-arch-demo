@ignore
Feature: 取消一張訂單並等到訂單、庫存與出貨單都取消

  Scenario:
    * def cancellation = { requestId: '#(newId())', requestedAt: '#(now())', reason: '派工情境結束' }
    Given url fulfillmentUrl
    And path 'orders', orderId, 'cancellation-requests'
    And request cancellation
    When method post
    Then status 202

    Given url fulfillmentUrl
    And path 'demo', 'orders', orderId, 'fulfillment'
    And retry until response.order.status == 'CANCELLED' && response.stockOperation.operation.state == 'CANCELLED' && response.shipments[0].status == 'CANCELLED'
    When method get
    Then status 200
