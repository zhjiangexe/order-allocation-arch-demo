@ignore
Feature: 下一張訂單，放行後由情境把它整張揀完

  Scenario:
    * def placed = call read('place-order-awaiting-release.feature') { sku: '#(sku)', quantity: '#(quantity)' }
    * def orderId = placed.orderId
    * def shipmentId = placed.shipmentId
    * def externalOrderNo = placed.externalOrderNo
    * call read('pick-shipment.feature') { shipmentId: '#(shipmentId)' }
