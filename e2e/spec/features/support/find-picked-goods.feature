@ignore
Feature: 找到取消的訂單已經拿走的貨，全部找到

  Scenario:
    Given url outboundUrl
    And path 'facilities', facilityId, 'putback-works'
    And retry until response.filter(x => x.orderId == orderId).length == 1
    When method get
    Then status 200
    * def putbackWork = response.filter(x => x.orderId == orderId)[0]
    And match putbackWork.status == 'FINDING'
    Given url outboundUrl
    And path 'putback-works', putbackWork.putbackWorkId, 'found'
    And request { lines: '#(putbackWork.lines.map(x => ({ pickTaskId: x.pickTaskId, quantity: x.pickedQuantity })))' }
    When method post
    Then status 200
    And match response.status == 'PUTTING_BACK'
    * def lines = response.lines.map(x => karate.merge(x, { putbackWorkId: putbackWork.putbackWorkId }))
