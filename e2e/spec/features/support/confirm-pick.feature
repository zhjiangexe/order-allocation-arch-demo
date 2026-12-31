@ignore
Feature: 確認一筆揀貨
  Scenario:
    Given url outboundUrl
    And path 'pick-tasks', pickTaskId, 'confirm'
    And request body
    When method post
    Then status 200
