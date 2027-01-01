# 業務規格：e2e/biz-bdd/features/staging-setup.feature
@staging
Feature: 兩種模式的門口建檔與集貨開關
  同一份情境在 Events 與 Temporal 各跑一次，結果必須相同。
  倉庫模擬預設關閉，由情境放行、揀貨與包裝。

  Background:
    * configure retry = { count: 90, interval: 1000 }
    # 兩種模式共用資料庫，使用各自的 SKU，避免互相影響庫存。
    * def sku = orchestrationMode == 'temporal' ? 'E2E-TMP-STAGE' : 'E2E-EVT-STAGE'

  # case-id: STG-001
  Scenario: 倉庫的門口可以新增、修改與停用；代碼不能重複，每次都留下紀錄
    * def suffix = newId().substring(24)
    * def firstCode = 'KARATE-1-' + suffix
    * def secondCode = 'KARATE-2-' + suffix
    Given url outboundUrl
    And path 'facilities', facilityId, 'dock-doors'
    And request { code: '#(firstCode)', name: '一號門' }
    When method post
    Then status 200
    And match response contains { facilityId: '#(facilityId)', code: '#(firstCode)', name: '一號門', disabled: false }
    * def dockDoorId = response.dockDoorId
    Given url outboundUrl
    And path 'facilities', facilityId, 'dock-doors'
    And request { code: '#(secondCode)', name: '二號門' }
    When method post
    Then status 200
    Given url outboundUrl
    And path 'facilities', facilityId, 'dock-doors'
    And request { code: '#(firstCode)', name: '重複的門' }
    When method post
    Then status 409
    And match response.code == 'OUTBOUND_DOCK_DOOR_CODE_EXISTS'

    Given url outboundUrl
    And path 'facilities', facilityId, 'dock-doors', dockDoorId
    And request { code: '#(firstCode)', name: '一號門', disabled: true, reason: ' ' }
    When method put
    Then status 400
    Given url outboundUrl
    And path 'facilities', facilityId, 'dock-doors', dockDoorId
    And request { code: '#(firstCode)', name: '一號門', disabled: true, reason: '鐵捲門故障' }
    When method put
    Then status 200
    And match response.disabled == true
    Given url outboundUrl
    And path 'facilities', facilityId, 'dock-doors'
    When method get
    Then status 200
    And match response.filter(x => x.code == firstCode)[0].disabled == true
    And match response.filter(x => x.code == secondCode)[0].disabled == false
    Given url outboundUrl
    And path 'facilities', facilityId, 'dock-doors', dockDoorId, 'records'
    When method get
    Then status 200
    And match response == '#[2]'
    And match response[0] contains { before: { code: '#(firstCode)', name: '一號門', disabled: false }, after: { code: '#(firstCode)', name: '一號門', disabled: true }, reason: '鐵捲門故障' }
    And match response[1] contains { before: null, reason: null }
    * assert (response[0].userId != null) == signedIn

  # case-id: STG-002
  Scenario: 關閉集貨後放行的單，包裝完成就是已集貨；關閉之前放行的單照原本的做法
    Given url outboundUrl
    And path 'facilities', facilityId, 'outbound-settings'
    When method get
    Then status 200
    And match response == { facilityId: '#(facilityId)', stagingRequired: true }
    Given url outboundUrl
    And path 'facilities', facilityId, 'outbound-settings'
    And request { stagingRequired: false, reason: '' }
    When method put
    Then status 400

    * def releasedBefore = call read('support/place-order-and-pick.feature') { sku: '#(sku)', quantity: 2 }
    Given url outboundUrl
    And path 'facilities', facilityId, 'outbound-settings'
    And request { stagingRequired: false, reason: '包裝台就在門口' }
    When method put
    Then status 200
    And match response.stagingRequired == false
    * def releasedAfter = call read('support/place-order-and-pick.feature') { sku: '#(sku)', quantity: 3 }

    # 兩張都放行之後把集貨打開：放行時記下的做法不會改變。
    Given url outboundUrl
    And path 'facilities', facilityId, 'outbound-settings'
    And request { stagingRequired: true, reason: '恢復先集中到門口' }
    When method put
    Then status 200
    And match response.stagingRequired == true
    Given url outboundUrl
    And path 'facilities', facilityId, 'outbound-settings', 'records'
    When method get
    Then status 200
    And match response[0] contains { before: { stagingRequired: false }, after: { stagingRequired: true }, reason: '恢復先集中到門口' }
    And match response[1] contains { before: { stagingRequired: true }, after: { stagingRequired: false }, reason: '包裝台就在門口' }
    * assert (response[0].userId != null) == signedIn

    * call read('support/pack-in-one-carton.feature') { shipmentId: '#(releasedBefore.shipmentId)', quantity: 2, shipmentStatus: 'PACKED' }
    * call read('support/pack-in-one-carton.feature') { shipmentId: '#(releasedAfter.shipmentId)', quantity: 3, shipmentStatus: 'STAGED' }

    # 包裝完成記下操作的人；集貨由系統補記，沒有操作的人。
    Given url fulfillmentUrl
    And path 'orders', releasedAfter.orderId, 'records'
    And retry until response.filter(x => x.source == 'SHIPMENT' && x.type == 'STAGED').length == 1
    When method get
    Then status 200
    And match response.filter(x => x.source == 'SHIPMENT' && x.type == 'STAGED')[0].userId == null
    * assert (response.filter(x => x.source == 'SHIPMENT' && x.type == 'PACKED')[0].userId != null) == signedIn
    Given url fulfillmentUrl
    And path 'orders', releasedBefore.orderId, 'records'
    And retry until response.filter(x => x.source == 'SHIPMENT' && x.type == 'PACKED').length == 1
    When method get
    Then status 200
    And match response.filter(x => x.source == 'SHIPMENT' && x.type == 'STAGED') == []

    # 已集貨但還沒交運的單仍然可以取消，由倉庫人員放回儲位。
    * call read('support/cancel-picked-order.feature') { orderId: '#(releasedAfter.orderId)' }
    * call read('support/cancel-picked-order.feature') { orderId: '#(releasedBefore.orderId)' }
