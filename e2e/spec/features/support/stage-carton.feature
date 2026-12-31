@ignore
Feature: 把箱子放到班車的門口

  Scenario:
    Given url outboundUrl
    And path 'facilities', facilityId, 'cartons', cartonNo, 'staging'
    And request { scannedDockDoorId: '#(dockDoorId)' }
    When method post
    Then status 200
