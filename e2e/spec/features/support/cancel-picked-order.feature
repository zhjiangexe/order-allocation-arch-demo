@ignore
Feature: 取消一張已經揀過貨的訂單，由倉庫人員找到貨並放回原來的儲位

  Scenario:
    Given url fulfillmentUrl
    And path 'orders', orderId, 'cancellation-requests'
    And request { requestId: '#(newId())', requestedAt: '#(now())', reason: '情境取消' }
    When method post
    Then status 202

    * def found = call read('find-picked-goods.feature') { orderId: '#(orderId)' }
    * call read('put-back-line.feature') found.lines

    Given url fulfillmentUrl
    And path 'demo', 'orders', orderId, 'fulfillment'
    And retry until response.order.status == 'CANCELLED' && response.stockOperation.operation.state == 'CANCELLED' && response.shipments[0].status == 'CANCELLED'
    When method get
    Then status 200
