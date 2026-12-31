@ignore
Feature: 新增一個門口，並開一班停在那裡的物流商班車

  Scenario:
    * def dockDoorCode = 'KARATE-LOAD-' + newId().substring(24)
    Given url outboundUrl
    And path 'facilities', facilityId, 'dock-doors'
    And request { code: '#(dockDoorCode)', name: '班車情境的門' }
    When method post
    Then status 200
    * def dockDoorId = response.dockDoorId
    * def loadId = newId()
    Given url outboundUrl
    And path 'facilities', facilityId, 'outbound-loads'
    And request { loadId: '#(loadId)', deliveryMethod: 'CARRIER', carrierId: '#(carrierId)', dockDoorId: '#(dockDoorId)', plannedDepartureAt: '2099-01-01T10:00:00Z' }
    When method post
    Then status 200
    And match response == { loadId: '#(loadId)', changed: true }
