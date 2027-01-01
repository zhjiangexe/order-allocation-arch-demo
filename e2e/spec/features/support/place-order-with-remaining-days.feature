@ignore
Feature: 下一張訂單，明細可以指定出貨時至少剩幾天，並等到庫存作業到達指定狀態

  Scenario:
    * def buildOrderRequest = read('build-order-request.js')
    Given url orderingUrl
    And path 'orders'
    And request buildOrderRequest({ ownerId: ownerId, facilityId: facilityId, externalOrderNo: 'KARATE-FRESH-' + newId(), lines: [line] })
    When method post
    Then status 200
    * def placed = response
    * def orderId = response.orderId

    Given url fulfillmentUrl
    And path 'demo', 'orders', orderId, 'fulfillment'
    And retry until response.stockOperation != null && response.stockOperation.operation.state == operationState
    When method get
    Then status 200
