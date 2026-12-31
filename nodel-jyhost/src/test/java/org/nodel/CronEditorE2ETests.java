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
 * Real-browser coverage for the 'format: "cron"' editor (issues #411 / #196), in the
 * node UI and on a custom dashboard.
 */
@Tag("e2e")
public class CronEditorE2ETests extends TestBase {

    private static final String TECH_NODE = "Cron Editor Test";

    private static final String DASH_NODE = "Cron Dashboard Test";

    private static final String FORMS_NODE = "Cron Forms Test";

    private static final String CRON_PARAM_SCRIPT =
        "param_schedule = Parameter({'title': 'Schedule', 'schema': {'type': 'string', 'format': 'cron',\n" +
        "    'title': 'Cron', 'desc': 'Format: <minute> <hour> <day> <month> <day of week>'}})\n" +
        "\n" +
        "def main():\n" +
        "    console.info('Cron editor test started')\n";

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
        saveParameters(TECH_NODE, "{\"schedule\":\"0 17 * * FRI\"}");
        openParameters(TECH_NODE);

        assertFeedback(page.locator(".nodel-params .form-group").first(), "at 17:00 on Fridays, next: .*", "");
    }

    @Test
    public void testSavedListItemsShowFeedback() {
        saveParameters(FORMS_NODE, "{\"schedules\":[{\"cron\":\"0 17 * * FRI\"},{\"cron\":\"61 * * * *\"}]}");
        openParameters(FORMS_NODE);
        page.locator(".nodel-params .panel-heading").click();

        Locator items = page.locator(".nodel-params .form-group");
        assertFeedback(items.nth(0), "at 17:00 on Fridays, next: .*", "");
        assertFeedback(items.nth(1), ".* not in range .*", "has-error");
    }

    @Test
    public void testFeedbackFollowsAnOutsideUpdate() {
        recreatePage();
        navigateToNode(FORMS_NODE);

        Locator group = page.locator(".nodel-actsig .form-group").first();
        group.locator("input").fill("61 * * * *");
        assertFeedback(group, ".* not in range .*", "has-error");

        // somebody else calls the action, which updates the form
        APIResponse call = apiPost("/nodes/" + encode(FORMS_NODE) + "/actions/SetSchedule/call", "{\"arg\":\"0 17 * * FRI\"}");
        assertEquals(200, call.status(), "the action should be accepted");
        assertFeedback(group, "at 17:00 on Fridays, next: .*", "");
    }

    @Test
    public void testCronEditorOnCustomDashboard() {
        recreatePage();
        navigateToNode(DASH_NODE);

        exerciseCronEditor();
    }

    private void saveParameters(String nodeName, String json) {
        APIResponse save = apiPost("/nodes/" + encode(nodeName) + "/params/save", json);
        assertEquals(200, save.status(), "params/save should be accepted");
    }

    /**
     * Clicks 'Config' until it takes effect, as its handler is only wired once the node data has loaded.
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
     * @param expected a pattern for all of the text
     * @param style 'has-error', 'has-warning' or blank
     */
    private void assertFeedback(Locator group, String expected, String style) {
        Locator feedback = group.locator(".nodel-cron-feedback");
        String failure = pollUntil(() -> feedback.textContent().matches(expected)
                && group.getAttribute("class").replace("form-group", "").trim().equals(style),
                10000, 250, "feedback with \"" + expected + "\" and style \"" + style + "\"");
        assertTrue(failure == null, failure + "; it shows \"" + feedback.textContent() + "\" with class \"" + group.getAttribute("class") + "\"");
    }

    private void exerciseCronEditor() {
        waitForElement("input.nodel-cron");
        Locator input = page.locator("input.nodel-cron").first();
        Locator group = input.locator("xpath=ancestor::div[contains(@class,'form-group')][1]");

        input.fill("0 9 * * 1-5");
        assertFeedback(group, "at 09:00 on Mondays to Fridays, next: \\w+ \\d+ \\w+ 09:00 \\(.+\\)", "");

        // the way that a dashboard's own script would set it (here to the browser's timezone, which needn't be named)
        input.evaluate("input => $(input).attr('data-timezone', 'Pacific/Kiritimati').val('0 17 * * FRI').trigger('change')");
        assertFeedback(group, "at 17:00 on Fridays, next: Fri \\d+ \\w+ 17:00", "");
        String hover = group.locator(".nodel-cron-feedback").getAttribute("title");
        assertTrue(hover.matches("(Fri \\d+ \\w+ \\d{4} 17:00\\s*){3}"), "hovering should show the next three runs: " + hover);

        input.fill("0 9 30 2 *");
        assertFeedback(group, "at 09:00 on day 30 in February, never runs", "has-warning");

        input.fill("61 * * * *");
        assertFeedback(group, ".* not in range .*", "has-error");

        Locator feedback = group.locator(".nodel-cron-feedback");
        input.fill("");
        String failure = pollUntil(
                () -> feedback.textContent().trim().isEmpty()
                        && !group.getAttribute("class").contains("has-error"),
                10000, 250, "feedback to clear");
        assertTrue(failure == null, String.valueOf(failure));
    }

}
