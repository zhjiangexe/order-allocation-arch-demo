@ignore
Feature: 確認複查數到的結果

  Scenario:
    * if (confirmedBy) karate.configure('headers', { Authorization: 'Bearer ' + confirmedBy })
    Given url inventoryUrl
    And path 'recounts', recountId, 'counts', countId, 'confirmation'
    When method post
    Then match responseStatus == expectedStatus
