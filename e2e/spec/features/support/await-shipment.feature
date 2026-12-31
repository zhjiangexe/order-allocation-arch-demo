@ignore
Feature: 等到一張訂單的出貨單與庫存作業到達指定狀態

  Scenario:
    Given url fulfillmentUrl
    And path 'demo', 'orders', orderId, 'fulfillment'
    And retry until response.shipments.length == 1 && response.shipments[0].status == shipmentStatus && response.shipments[0].waveId == waveId && response.stockOperation.operation.state == operationState
    When method get
    Then status 200
