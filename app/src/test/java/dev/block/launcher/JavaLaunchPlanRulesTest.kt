package dev.block.launcher

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class JavaLaunchPlanRulesTest {
    @Test
    fun missingRulesAllowLibrary() {
        assertTrue(JavaLaunchPlan.isAllowed(null))
    }

    @Test
    fun denyRuleBlocksLibrary() {
        val rules = JSONArray().put(JSONObject().put("action", "disallow"))
        assertFalse(JavaLaunchPlan.isAllowed(rules))
    }

    @Test
    fun laterMatchingRuleOverridesEarlierRule() {
        val rules = JSONArray()
            .put(JSONObject().put("action", "allow"))
            .put(JSONObject().put("action", "disallow"))
            .put(JSONObject().put("action", "allow"))
        assertTrue(JavaLaunchPlan.isAllowed(rules))
    }

    @Test
    fun featureRuleRequiresMatchingFeatureValue() {
        val rules = JSONArray().put(
            JSONObject()
                .put("action", "allow")
                .put("features", JSONObject().put("has_custom_resolution", true))
        )
        assertFalse(JavaLaunchPlan.isAllowed(rules, emptyMap()))
        assertTrue(JavaLaunchPlan.isAllowed(rules, mapOf("has_custom_resolution" to true)))
    }

    @Test
    fun nonMatchingOperatingSystemRuleIsIgnored() {
        val rules = JSONArray().put(
            JSONObject()
                .put("action", "allow")
                .put("os", JSONObject().put("name", "windows"))
        )
        assertFalse(JavaLaunchPlan.isAllowed(rules))
    }
}
