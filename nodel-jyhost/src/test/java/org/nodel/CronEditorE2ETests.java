package org.nodel;

import com.microsoft.playwright.APIResponse;
import com.microsoft.playwright.Browser;
import com.microsoft.playwright.Locator;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Real-browser coverage for the restored 'format: "cron"' editor (issues #411 / #196):
 * a parameter declared with the cron format renders as a text input with live,
 * host-backed validation and schedule feedback — both in the technical node UI and
 * on a custom dashboard (the shared path Frontend/Mk2-style nodes consume).
 */
@Tag("e2e")
public class CronEditorE2ETests extends TestBase {

    private static final String TECH_NODE = "Cron Editor Test";

    private static final String DASH_NODE = "Cron Dashboard Test";

    private static final String FORMS_NODE = "Cron Forms Test";

    /**
     * (the schema shape the retired scheduler recipes used)
     */
    private static final String CRON_PARAM_SCRIPT =
        "param_schedule = Parameter({'title': 'Schedule', 'schema': {'type': 'string', 'format': 'cron',\n" +
        "    'title': 'Cron', 'desc': 'Format: <minute> <hour> <day> <month> <day of week>'}})\n" +
        "\n" +
        "def main():\n" +
        "    console.info('Cron editor test started')\n";

    /**
     * Saved schedules in a list, and one in an action that others can call.
     */
    private static final String FORMS_SCRIPT =
        "param_schedules = Parameter({'title': 'Schedules', 'schema': {'type': 'array', 'items': {'type': 'object',\n" +
        "    'properties': {'cron': {'type': 'string', 'format': 'cron'}}}}})\n" +
        "\n" +
        "@local_action({'schema': {'type': 'string', 'format': 'cron'}})\n" +
        "def SetSchedule(arg):\n" +
        "    console.info('schedule set')\n" +
        "\n" +
        "def main():\n" +
        "    console.info('Cron forms test started')\n";

    /**
     * A minimal Frontend/Mk2-style dashboard: node-local content that pulls the shared
     * v1 assets and embeds the schema-driven parameters form.
     */
    private static final String DASHBOARD_XML =
        "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n" +
        "<?xml-stylesheet type=\"text/xsl\" href=\"v1/index.xsl\"?>\n" +
        "<pages title='Cron Dashboard Test' xmlns:xsi='http://www.w3.org/2001/XMLSchema-instance' xsi:noNamespaceSchemaLocation='v1/index.xsd'>\n" +
        "  <page title='Setup'>\n" +
        "    <row>\n" +
        "      <column sm='6'>\n" +
        "        <title>Parameters</title>\n" +
        "        <nodel type='params'/>\n" +
        "      </column>\n" +
        "    </row>\n" +
        "  </page>\n" +
        "</pages>\n";

    @BeforeAll
    public static void setup() {
        initBrowser();
        // run times must be the host's, so look at them from a timezone that no host is likely to use
        context = browser.newContext(new Browser.NewContextOptions().setTimezoneId("Pacific/Kiritimati"));

        assumeTrue(createTestNode(TECH_NODE, CRON_PARAM_SCRIPT), "technical-UI test node must initialise");
        assumeTrue(createTestNode(DASH_NODE, CRON_PARAM_SCRIPT), "dashboard test node must initialise");
        assumeTrue(createTestNode(FORMS_NODE, FORMS_SCRIPT), "forms test node must initialise");

        APIResponse response = uploadNodeFile(DASH_NODE, "content/index.xml", DASHBOARD_XML);
        assertEquals(200, response.status(), "content/index.xml upload should return 200");
    }

    @AfterAll
    public static void teardown() {
        deleteTestNode(TECH_NODE);
        deleteTestNode(DASH_NODE);
        deleteTestNode(FORMS_NODE);
        closeBrowser();
    }

    @Test
    public void testCronEditorInTechnicalUi() {
        openParameters(TECH_NODE);

        exerciseCronEditor();
    }

    @Test
    public void testSavedExpressionFeedbackShowsOnLoad() {
        // a saved expression must show its feedback (or its error) as soon as the form
        // is populated, without waiting for the user to touch the field
        saveParameters(TECH_NODE, "{\"schedule\":\"0 17 * * FRI\"}");
        openParameters(TECH_NODE);

        assertFeedback(page.locator(".nodel-params .form-group").first(), "at 17:00 on Fridays", "");
    }

    @Test
    public void testSavedListItemsShowFeedback() {
        saveParameters(FORMS_NODE, "{\"schedules\":[{\"cron\":\"0 17 * * FRI\"},{\"cron\":\"61 * * * *\"}]}");
        openParameters(FORMS_NODE);
        page.locator(".nodel-params .panel-heading").click();

        Locator items = page.locator(".nodel-params .form-group");
        assertFeedback(items.nth(0), "at 17:00 on Fridays", "");
        assertFeedback(items.nth(1), "not in range", "has-error");
    }

    @Test
    public void testFeedbackFollowsAnOutsideUpdate() {
        recreatePage();
        navigateToNode(FORMS_NODE);

        Locator group = page.locator(".nodel-actsig .form-group").first();
        group.locator("input").fill("61 * * * *");
        assertFeedback(group, "not in range", "has-error");

        // somebody else calls the action, which updates the form
        APIResponse call = apiPost("/nodes/" + encode(FORMS_NODE) + "/actions/SetSchedule/call", "{\"arg\":\"0 17 * * FRI\"}");
        assertEquals(200, call.status(), "the action should be accepted");
        assertFeedback(group, "at 17:00 on Fridays", "");
    }

    @Test
    public void testCronEditorOnCustomDashboard() {
        // the Frontend/Mk2-style path: node-local index.xml rendered through the shared
        // v1 pipeline; the same editor and host-backed feedback with no per-node code
        recreatePage();
        navigateToNode(DASH_NODE);

        exerciseCronEditor();
    }

    private void saveParameters(String nodeName, String json) {
        APIResponse save = apiPost("/nodes/" + encode(nodeName) + "/params/save", json);
        assertEquals(200, save.status(), "params/save should be accepted");
    }

    /**
     * Opens the 'Config' page, where the parameters form lives. The page-switch handler is
     * wired only once node data has loaded, so this keeps clicking until it takes effect.
     */
    private void openParameters(String nodeName) {
        recreatePage();
        navigateToNode(nodeName);

        Locator configNav = page.locator("[data-nav=Config]").first();
        String failure = pollUntil(() -> {
            configNav.click();
            return page.locator(".nodel-params .base.bound").isVisible();
        }, 30000, 500, "the 'Config' page to present the parameters");
        assertTrue(failure == null, String.valueOf(failure));
    }

    /**
     * @param style 'has-error', 'has-warning' or blank
     */
    private void assertFeedback(Locator group, String expected, String style) {
        Locator feedback = group.locator(".nodel-cron-feedback");
        String failure = pollUntil(() -> feedback.textContent().contains(expected)
                && group.getAttribute("class").replace("form-group", "").trim().equals(style),
                10000, 250, "feedback with \"" + expected + "\" and style \"" + style + "\"");
        assertTrue(failure == null, failure + "; it shows \"" + feedback.textContent() + "\" with class \"" + group.getAttribute("class") + "\"");
    }

    /**
     * Types valid and invalid expressions and asserts the live feedback both ways.
     */
    private void exerciseCronEditor() {
        waitForElement("input.nodel-cron");
        Locator input = page.locator("input.nodel-cron").first();
        Locator group = input.locator("xpath=ancestor::div[contains(@class,'form-group')][1]");

        // a valid expression shows the description and the next few executions
        input.fill("0 9 * * 1-5");
        assertFeedback(group, "at 09:00 on Mondays to Fridays", "");
        assertFeedback(group, " 09:00\nthen: ", "");

        // the way that a dashboard's own script would set it
        input.evaluate("input => $(input).val('0 17 * * FRI').trigger('change')");
        assertFeedback(group, "at 17:00 on Fridays", "");

        // one that can never fire says so
        input.fill("0 9 30 2 *");
        assertFeedback(group, "never runs", "has-warning");

        // an invalid expression shows the reason with error styling
        input.fill("61 * * * *");
        assertFeedback(group, "not in range", "has-error");

        // clearing the field clears the feedback
        Locator feedback = group.locator(".nodel-cron-feedback");
        input.fill("");
        String failure = pollUntil(
                () -> feedback.textContent().trim().isEmpty()
                        && !group.getAttribute("class").contains("has-error"),
                10000, 250, "feedback to clear");
        assertTrue(failure == null, String.valueOf(failure));
    }

}
