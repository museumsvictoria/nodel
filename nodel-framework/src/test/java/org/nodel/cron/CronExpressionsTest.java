package org.nodel.cron;

/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 */

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Collections;

import org.joda.time.DateTime;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.nodel.GitHubIssue;
import org.nodel.cron.CronExpressions.CompiledExpression;

@GitHubIssue("https://github.com/museumsvictoria/nodel/issues/411")
public class CronExpressionsTest {

    private final static ZoneId MELBOURNE = ZoneId.of("Australia/Melbourne");

    private final static ZoneId LONDON = ZoneId.of("Europe/London");

    private static ZonedDateTime next(String expression, ZonedDateTime from) {
        return CronExpressions.nextOccurrence(CronExpressions.parse(expression), from);
    }

    private static ZonedDateTime previous(String expression, ZonedDateTime from) {
        return CronExpressions.previousOccurrence(CronExpressions.parse(expression), from);
    }

    // syntax and validation

    @ParameterizedTest
    @ValueSource(strings = {
            "* * * * *",
            "0 9 * * 1-5",
            "*/15 8-18 * * MON-FRI",
            "0 0 1 JAN,JUL *",
            "30 4 1,15 * 5",
            "0 22 * * 0",
            "0 22 * * 7",
            "0 22 * * SUN",
            "5 0 * 8 *",
            "0 0 30 2 *",
            "  * * * * *  " })
    public void acceptsStandardFiveFieldExpressions(String expression) {
        assertTrue(CronExpressions.isValid(expression), expression);
        assertNull(CronExpressions.validate(expression), expression);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "",
            "   ",
            "* * * *",
            "* * * * * *",
            "60 * * * *",
            "* 24 * * *",
            "* * 0 * *",
            "* * * 13 *",
            "* * * * 8",
            "a b c d e",
            "*/0 * * * *",
            "1-5-7 * * * *",
            "0 9 * * FRI-MON",
            "SUN-5 * * * *",
            "0|30 9 * * *",
            "0 9 * * *||0 17 * * *",
            "@daily" })
    public void rejectsInvalidExpressions(String expression) {
        assertFalse(CronExpressions.isValid(expression), expression);
        assertNotNull(CronExpressions.validate(expression), expression);
        assertThrows(IllegalArgumentException.class, () -> CronExpressions.parse(expression), expression);
    }

    @Test
    public void rejectsNull() {
        assertFalse(CronExpressions.isValid(null));
        assertThrows(IllegalArgumentException.class, () -> CronExpressions.parse(null));
    }

    @Test
    public void validationMessagesCarryTheReason() {
        assertTrue(CronExpressions.validate("60 * * * *").contains("[0, 59]"));
        assertTrue(CronExpressions.validate("* * * *").contains("4"));
    }

    @Test
    public void boundsExpressionWorkBeforeParsing() {
        String accepted = String.join(",", Collections.nCopies(252, "0")) + " * * * *";
        String rejected = String.join(",", Collections.nCopies(253, "0")) + " * * * *";

        assertEquals(511, accepted.length());
        assertTrue(CronExpressions.isValid(accepted));

        assertEquals(513, rejected.length());
        String error = CronExpressions.validate(rejected);
        assertTrue(error.contains("maximum 512"));
        assertFalse(error.contains(rejected));

        CronInfo info = CronExpressions.summarize(rejected, null);
        assertFalse(info.valid);
        assertNull(info.expression);
        assertTrue(info.error.length() < 128);
    }

    // human-readable descriptions

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "* * * * *        | every minute",
            "*/5 * * * *      | every 5 minutes",
            "*/40 * * * *     | at minutes 0 and 40 of every hour",
            "5 * * * *        | at minute 5 of every hour",
            "0,30 */2 * * *   | at minutes 0 and 30 every 2 hours",
            "*/15 9-17 * * *  | every 15 minutes in hours 9 to 17",
            "30 9,17 * * *    | at 09:30 and 17:30",
            "0 9-17 * * 1-5   | every hour from 09:00 to 17:00 on Mondays to Fridays",
            "0 17 * * FRI     | at 17:00 on Fridays",
            "0 9 * * SUN-THU  | at 09:00 on Sundays to Thursdays",
            "0 9 * * */2      | at 09:00 on Sundays, Tuesdays, Thursdays and Saturdays",
            "0 9 * * MON/2    | at 09:00 on Mondays, Wednesdays, Fridays and Sundays",
            "0 9 * * 0-7      | at 09:00 on Sundays to Saturdays",
            "0 9 */10 * *     | at 09:00 on days 1, 11, 21 and 31",
            "0 9 1-5,10 * *   | at 09:00 on days 1 to 5 and 10",
            "0 0 1 JAN *      | at 00:00 on day 1 in January",
            "0 9 * */3 *      | at 09:00 in January, April, July and October",
            "0 9 13 3 FRI     | at 09:00 on day 13 or on Fridays, in March" })
    public void describesInPlainEnglish(String expression, String description) {
        assertEquals(description, CronExpressions.describe(expression));
    }

    @Test
    public void describeRejectsInvalidExpressions() {
        assertThrows(IllegalArgumentException.class, () -> CronExpressions.describe("not a cron"));
    }

    // timezones

    @Test
    public void hostTimezoneAppliesByDefault() {
        assertEquals(ZoneId.systemDefault(), CronExpressions.resolveTimeZone(null));
        assertEquals(ZoneId.systemDefault(), CronExpressions.resolveTimeZone(""));
        assertEquals(ZoneId.systemDefault(), CronExpressions.resolveTimeZone("  "));
    }

    @Test
    public void resolvesIanaTimezones() {
        assertEquals(MELBOURNE, CronExpressions.resolveTimeZone("Australia/Melbourne"));
        assertEquals(LONDON, CronExpressions.resolveTimeZone(" Europe/London "));
    }

    @Test
    public void rejectsUnknownTimezones() {
        assertThrows(IllegalArgumentException.class, () -> CronExpressions.resolveTimeZone("Mars/OlympusMons"));
    }

    @Test
    public void rejectsOversizedTimezoneWithoutEchoingIt() {
        String timeZone = String.join("", Collections.nCopies(CronExpressions.MAX_TIME_ZONE_LENGTH + 1, "A"));

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> CronExpressions.resolveTimeZone(timeZone));
        assertTrue(error.getMessage().contains("maximum 128"));
        assertFalse(error.getMessage().contains(timeZone));

        CronInfo info = CronExpressions.summarize("* * * * *", timeZone);
        assertFalse(info.valid);
        assertTrue(info.error.length() < 128);
    }

    @Test
    public void publicApiDoesNotExposeCronUtilsTypes() {
        for (Method method : CronExpressions.class.getDeclaredMethods()) {
            if (!Modifier.isPublic(method.getModifiers()))
                continue;

            assertFalse(isCronUtilsType(method.getReturnType()), method.toString());
            for (Class<?> parameterType : method.getParameterTypes())
                assertFalse(isCronUtilsType(parameterType), method.toString());
        }
    }

    private static boolean isCronUtilsType(Class<?> type) {
        while (type.isArray())
            type = type.getComponentType();

        return type.getName().startsWith("com.cronutils.");
    }

    // Sunday semantics: 0, 7 and 'SUN' are the same day

    @ParameterizedTest
    @ValueSource(strings = { "0 22 * * 0", "0 22 * * 7", "0 22 * * SUN" })
    public void sundayAcceptedAsZeroSevenOrName(String expression) {
        // from a Saturday midday
        ZonedDateTime saturday = ZonedDateTime.of(2026, 7, 18, 12, 0, 0, 0, MELBOURNE);

        assertEquals(ZonedDateTime.of(2026, 7, 19, 22, 0, 0, 0, MELBOURNE), next(expression, saturday));
        assertEquals(ZonedDateTime.of(2026, 7, 12, 22, 0, 0, 0, MELBOURNE), previous(expression, saturday));
    }

    @ParameterizedTest
    @ValueSource(strings = { "0 9 * * SUN-THU", "0 9 * * sun-thu", "0 9 * * SUN-4", "0 9 * * 0-4" })
    public void sundayCanBeginARange(String expression) {
        // from a Thursday midday, so Friday and Saturday are passed over
        ZonedDateTime thursday = ZonedDateTime.of(2026, 7, 16, 12, 0, 0, 0, MELBOURNE);

        assertEquals(ZonedDateTime.of(2026, 7, 19, 9, 0, 0, 0, MELBOURNE), next(expression, thursday));
    }

    @Test
    public void sundayToSundayIsOneDay() {
        ZonedDateTime sunday9am = ZonedDateTime.of(2026, 7, 19, 9, 0, 0, 0, MELBOURNE);

        assertEquals(sunday9am.plusWeeks(1), next("0 9 * * SUN-SUN", sunday9am));
    }

    // named months and weekdays

    @Test
    public void namedMonths() {
        ZonedDateTime midJuly = ZonedDateTime.of(2026, 7, 16, 12, 0, 0, 0, MELBOURNE);
        assertEquals(ZonedDateTime.of(2027, 1, 1, 0, 0, 0, 0, MELBOURNE), next("0 0 1 JAN *", midJuly));
    }

    @Test
    public void namedWeekdays() {
        // 2026-07-16 is a Thursday
        ZonedDateTime thursday = ZonedDateTime.of(2026, 7, 16, 12, 0, 0, 0, MELBOURNE);
        assertEquals(ZonedDateTime.of(2026, 7, 17, 9, 0, 0, 0, MELBOURNE), next("0 9 * * MON-FRI", thursday));
        assertEquals(ZonedDateTime.of(2026, 7, 20, 9, 0, 0, 0, MELBOURNE), next("0 9 * * MON", thursday));
    }

    // previous / next calculation

    @Test
    public void nextIsStrictlyAfterAndPreviousStrictlyBefore() {
        // from exactly an occurrence (Friday 09:00) neither direction returns that occurrence
        ZonedDateTime friday9am = ZonedDateTime.of(2026, 7, 10, 9, 0, 0, 0, MELBOURNE);

        assertEquals(ZonedDateTime.of(2026, 7, 13, 9, 0, 0, 0, MELBOURNE), next("0 9 * * MON-FRI", friday9am));
        assertEquals(ZonedDateTime.of(2026, 7, 9, 9, 0, 0, 0, MELBOURNE), previous("0 9 * * MON-FRI", friday9am));
    }

    @Test
    public void dayOfMonthAndDayOfWeekActAsAUnion() {
        // standard UNIX CRON: when both are restricted, either match fires
        // (2026-07-17 is a Friday, not the 13th)
        ZonedDateTime thursday = ZonedDateTime.of(2026, 7, 16, 12, 0, 0, 0, MELBOURNE);
        assertEquals(ZonedDateTime.of(2026, 7, 17, 0, 0, 0, 0, MELBOURNE), next("0 0 13 * FRI", thursday));
    }

    @Test
    public void impossibleDateNeverFires() {
        // February 30 is syntactically valid but has no occurrence
        ZonedDateTime from = ZonedDateTime.of(2026, 7, 16, 12, 0, 0, 0, MELBOURNE);
        assertNull(next("0 0 30 2 *", from));
        assertNull(previous("0 0 30 2 *", from));
    }

    // daylight-saving transitions

    @Test
    public void dstGapSkipsNonexistentOccurrence() {
        // Melbourne spring-forward 2026-10-04: 02:00 jumps to 03:00, so 02:30 never happens that day
        ZonedDateTime beforeGap = ZonedDateTime.of(2026, 10, 3, 12, 0, 0, 0, MELBOURNE);

        ZonedDateTime next = next("30 2 * * *", beforeGap);
        assertEquals(ZonedDateTime.of(2026, 10, 5, 2, 30, 0, 0, MELBOURNE), next);
        assertEquals("+11:00", next.getOffset().getId());
    }

    @Test
    public void dstGapSkipsNonexistentOccurrenceNorthernHemisphere() {
        // London spring-forward 2026-03-29: 01:00 jumps to 02:00, so 01:30 never happens that day
        ZonedDateTime beforeGap = ZonedDateTime.of(2026, 3, 28, 12, 0, 0, 0, LONDON);

        ZonedDateTime next = next("30 1 * * *", beforeGap);
        assertEquals(ZonedDateTime.of(2026, 3, 30, 1, 30, 0, 0, LONDON), next);
        assertEquals("+01:00", next.getOffset().getId());
    }

    @Test
    public void dailyOccurrenceInDstOverlapFiresOnce() {
        // Melbourne fall-back 2026-04-05: 03:00 rewinds to 02:00, so wall-clock 02:30 happens twice;
        // a once-a-day expression applies at the first (daylight-saving) pass
        ZonedDateTime beforeOverlap = ZonedDateTime.of(2026, 4, 4, 12, 0, 0, 0, MELBOURNE);

        ZonedDateTime first = next("30 2 * * *", beforeOverlap);
        assertEquals(ZonedDateTime.of(2026, 4, 5, 2, 30, 0, 0, MELBOURNE).withEarlierOffsetAtOverlap(), first);
        assertEquals("+11:00", first.getOffset().getId());

        // ... and the second wall-clock pass (+10:00) is not revisited
        ZonedDateTime following = next("30 2 * * *", first);
        assertEquals(ZonedDateTime.of(2026, 4, 6, 2, 30, 0, 0, MELBOURNE), following);
        assertEquals("+10:00", following.getOffset().getId());
    }

    // convenience (recipe-facing) calculations

    @Test
    public void nextAndPreviousExecutionUseTheGivenTimezone() {
        DateTime next = CronExpressions.nextExecution("* * * * *", "Australia/Melbourne");
        assertNotNull(next);
        assertTrue(next.isAfterNow());

        DateTime previous = CronExpressions.previousExecution("* * * * *", "Australia/Melbourne");
        assertNotNull(previous);
        assertTrue(previous.isBeforeNow());
    }

    @Test
    public void nextExecutionRejectsInvalidInput() {
        assertThrows(IllegalArgumentException.class, () -> CronExpressions.nextExecution("bad", null));
        assertThrows(IllegalArgumentException.class, () -> CronExpressions.nextExecution("* * * * *", "Not/AZone"));
    }

    // summaries (UI-facing)

    @Test
    public void summarizeValidExpression() {
        CronInfo info = CronExpressions.summarize("0 9 * * 1-5", "Australia/Melbourne");

        assertEquals("0 9 * * 1-5", info.expression);
        assertTrue(info.valid);
        assertNull(info.error);
        assertEquals("at 09:00 on Mondays to Fridays", info.description);
        assertEquals("Australia/Melbourne", info.timeZone);
        assertNotNull(info.previous);
        assertNotNull(info.next);
        assertTrue(info.next.isAfter(info.previous));

        assertNotNull(info.upcoming);
        assertEquals(CronInfo.UPCOMING_COUNT, info.upcoming.length);
        assertEquals(info.next, info.upcoming[0]);
        for (int i = 1; i < info.upcoming.length; i++)
            assertTrue(info.upcoming[i].isAfter(info.upcoming[i - 1]));
    }

    @Test
    public void summarizeInvalidExpression() {
        CronInfo info = CronExpressions.summarize("61 * * * *", null);

        assertFalse(info.valid);
        assertNotNull(info.error);
        assertNull(info.description);
        assertNull(info.next);
        assertNull(info.upcoming);
    }

    @Test
    public void summarizeUnknownTimezone() {
        CronInfo info = CronExpressions.summarize("* * * * *", "Nowhere/Special");

        assertFalse(info.valid);
        assertTrue(info.error.contains("Nowhere/Special"));
    }

    @Test
    public void summarizeDefaultsToHostTimezone() {
        CronInfo info = CronExpressions.summarize("* * * * *", null);

        assertTrue(info.valid);
        assertEquals(ZoneId.systemDefault().getId(), info.timeZone);
    }

    @Test
    public void summarizeNeverFiringExpression() {
        CronInfo info = CronExpressions.summarize("0 0 30 2 *", null);

        assertTrue(info.valid);
        assertNull(info.next);
        assertEquals(0, info.upcoming.length);
    }

    // java.time to JODATIME conversion

    @Test
    public void toDateTimePreservesInstantAndZone() {
        ZonedDateTime source = ZonedDateTime.of(2026, 7, 16, 9, 30, 0, 0, MELBOURNE);
        DateTime converted = CronExpressions.toDateTime(source);

        assertEquals(source.toInstant().toEpochMilli(), converted.getMillis());
        assertEquals("Australia/Melbourne", converted.getZone().getID());
        assertNull(CronExpressions.toDateTime(null));
    }

    @Test
    public void toDateTimeKeepsTheTimeOfDayInEveryTimezone() {
        // JODATIME has its own timezone rules, which can be older than Java's
        for (String id : ZoneId.getAvailableZoneIds()) {
            ZonedDateTime source = ZonedDateTime.of(2026, 12, 31, 9, 30, 0, 0, ZoneId.of(id));
            assertEquals("2026-12-31T09:30:00.000", CronExpressions.toDateTime(source).toLocalDateTime().toString(), id);
        }
    }

    @Test
    public void parseTrimsWhitespace() {
        CompiledExpression cron = CronExpressions.parse("  0 9 * * 1-5  ");
        assertNotNull(cron);
    }

}
