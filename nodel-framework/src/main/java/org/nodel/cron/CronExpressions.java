package org.nodel.cron;

/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 */

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.time.Month;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.IntFunction;

import org.joda.time.DateTime;
import org.joda.time.DateTimeZone;
import org.nodel.Strings;

import com.cronutils.model.Cron;
import com.cronutils.model.CronType;
import com.cronutils.model.definition.CronDefinition;
import com.cronutils.model.definition.CronDefinitionBuilder;
import com.cronutils.model.time.ExecutionTime;
import com.cronutils.parser.CronParser;

/**
 * The authoritative CRON expression support for the host: parsing, validation,
 * human-readable descriptions and previous / next execution-time calculation.
 *
 * Standard five-field UNIX expressions apply — minute, hour, day-of-month, month,
 * day-of-week — including names (e.g. 'MON', 'JAN') and Sunday as 0 or 7. The host
 * timezone applies unless an IANA timezone (e.g. 'Australia/Melbourne') is given.
 *
 * Occurrences that fall inside a daylight-saving gap are skipped. In the hour that repeats
 * when the clock goes back, an occurrence may apply on the first pass, the second or both,
 * depending on the expression.
 */
public class CronExpressions {

    /**
     * Keeps parser and descriptor work bounded for network-facing callers.
     */
    public static final int MAX_EXPRESSION_LENGTH = 512;

    /**
     * Keeps timezone lookup and validation responses bounded.
     */
    public static final int MAX_TIME_ZONE_LENGTH = 128;

    /**
     * Framework-owned compiled form so cron-utils remains an implementation detail.
     */
    public static final class CompiledExpression {

        private final Cron _cron;

        private CompiledExpression(Cron cron) {
            _cron = cron;
        }

    }

    /**
     * (standard five-field UNIX crontab, Sunday as 0 or 7)
     */
    private static final CronDefinition s_definition = CronDefinitionBuilder.instanceDefinitionFor(CronType.UNIX);

    /**
     * (thread-safe)
     */
    private static final CronParser s_parser = new CronParser(s_definition);

    /**
     * Parses and validates an expression, throwing with a friendly message on failure.
     */
    public static CompiledExpression parse(String expression) {
        if (expression != null && expression.length() > MAX_EXPRESSION_LENGTH)
            throw new IllegalArgumentException("CRON expression is too long (maximum " + MAX_EXPRESSION_LENGTH + " characters).");

        if (Strings.isBlank(expression))
            throw new IllegalArgumentException("No CRON expression was provided.");

        // (would otherwise be taken as several schedules in one)
        if (expression.contains("|"))
            throw new IllegalArgumentException("Invalid CRON expression - '|' is not supported.");

        // cron-utils takes 'SUN' as 7, which can't begin a range
        String normalised = expression.trim().replaceAll("(?i)\\bSUN-(?!SUN)(?=\\w\\S*$)", "0-");

        try {
            return new CompiledExpression(s_parser.parse(normalised).validate());

        } catch (IllegalArgumentException exc) {
            throw new IllegalArgumentException("Invalid CRON expression - " + friendlyMessage(exc), exc);
        }
    }

    /**
     * Whether an expression parses and validates.
     */
    public static boolean isValid(String expression) {
        return validate(expression) == null;
    }

    /**
     * Returns null when the expression is valid, otherwise the failure reason.
     */
    public static String validate(String expression) {
        try {
            parse(expression);
            return null;

        } catch (IllegalArgumentException exc) {
            return exc.getMessage();
        }
    }

    /**
     * A human-readable description of a valid expression e.g. 'at 09:00 on Mondays to Fridays'.
     * (throws IllegalArgumentException when invalid)
     */
    public static String describe(String expression) {
        return describe(parse(expression));
    }

    /**
     * (as above, for an already-parsed expression)
     */
    public static String describe(CompiledExpression expression) {
        // (any names are numbers by now)
        String[] fields = expression._cron.asString().split(" ");
        String minute = fields[0], hour = fields[1], day = fields[2], month = fields[3];

        // (a step from a single weekday goes on to 7, which is Sunday again)
        String weekday = fields[4].replaceAll("(^|,)([1-7])/", "$1$2-7/").replaceAll("\\b0-7\\b", "0-6");

        String text;
        if (minute.matches("\\d+") && hour.matches("[\\d,]+|\\d+-\\d+")) {
            text = (hour.contains("-") ? "every hour from " : "at ")
                    + list(hour, 0, 23, value -> LocalTime.of(value, Integer.parseInt(minute)).toString());
        } else {
            text = minute.equals("*") ? "every minute" : describeNumbers("at", "minute", minute, 0, 59);
            if (!hour.equals("*"))
                text += " " + describeNumbers("in", "hour", hour, 0, 23);
            else if (text.startsWith("at"))
                text += " of every hour";
        }

        if (!day.equals("*"))
            text += " " + describeNumbers("on", "day", day, 1, 31);

        // when both are restricted, either one applies
        if (!weekday.equals("*"))
            text += (day.equals("*") ? " on " : " or on ")
                    + list(weekday, 0, 6, value -> DayOfWeek.SUNDAY.plus(value).getDisplayName(TextStyle.FULL, Locale.ENGLISH) + "s");

        if (!month.equals("*"))
            text += (day.equals("*") || weekday.equals("*") ? " in " : ", in ")
                    + list(month, 1, 12, value -> Month.of(value).getDisplayName(TextStyle.FULL, Locale.ENGLISH));

        return text;
    }

    /**
     * e.g. 'every 15 minutes', 'on day 1' or 'in hours 9 to 17'
     */
    private static String describeNumbers(String preposition, String unit, String field, int min, int max) {
        // (only if the gaps are even, which they aren't for every 40 minutes or any number of days)
        if (min == 0 && field.matches("\\*/\\d+") && (max + 1) % Integer.parseInt(field.substring(2)) == 0)
            return "every " + field.substring(2) + " " + unit + "s";

        String numbers = list(field, min, max, String::valueOf);
        return preposition + " " + unit + (numbers.matches("\\d+") ? " " : "s ") + numbers;
    }

    /**
     * e.g. '1-5,10' as '1 to 5 and 10', with steps spelt out e.g. '1-5/2' as '1, 3 and 5'
     */
    private static String list(String field, int min, int max, IntFunction<String> name) {
        List<String> items = new ArrayList<>();

        for (String item : field.split(",")) {
            String[] step = item.split("/");
            String[] range = step[0].equals("*") ? new String[] { "" + min, "" + max } : step[0].split("-");
            int from = Integer.parseInt(range[0]);

            if (step.length == 1) {
                items.add(range.length == 1 ? name.apply(from) : name.apply(from) + " to " + name.apply(Integer.parseInt(range[1])));
            } else {
                int to = range.length == 1 ? max : Integer.parseInt(range[1]);
                for (int value = from; value <= to; value += Integer.parseInt(step[1]))
                    items.add(name.apply(value));
            }
        }

        int last = items.size() - 1;
        return last == 0 ? items.get(0) : String.join(", ", items.subList(0, last)) + " and " + items.get(last);
    }

    /**
     * Resolves an optional IANA timezone, falling back to the host timezone.
     * (throws IllegalArgumentException when unknown)
     */
    public static ZoneId resolveTimeZone(String timeZone) {
        if (timeZone != null && timeZone.length() > MAX_TIME_ZONE_LENGTH)
            throw new IllegalArgumentException("Timezone is too long (maximum " + MAX_TIME_ZONE_LENGTH + " characters).");

        if (Strings.isBlank(timeZone))
            return ZoneId.systemDefault();

        try {
            return ZoneId.of(timeZone.trim());

        } catch (Exception exc) {
            throw new IllegalArgumentException("Unknown timezone '" + timeZone.trim() + "' - an IANA timezone like 'Australia/Melbourne' is expected.");
        }
    }

    /**
     * The next occurrence strictly after 'from' (or null if the expression can never fire e.g. 'Feb 30').
     */
    public static ZonedDateTime nextOccurrence(CompiledExpression expression, ZonedDateTime from) {
        return nextOccurrence(ExecutionTime.forCron(expression._cron), from);
    }

    /**
     * (as above, reusing an ExecutionTime — construction is not cheap so batch queries should share one)
     */
    private static ZonedDateTime nextOccurrence(ExecutionTime executionTime, ZonedDateTime from) {
        Optional<ZonedDateTime> next = executionTime.nextExecution(from);
        return next.isPresent() ? next.get() : null;
    }

    /**
     * The most recent occurrence strictly before 'from' (or null).
     */
    public static ZonedDateTime previousOccurrence(CompiledExpression expression, ZonedDateTime from) {
        return previousOccurrence(ExecutionTime.forCron(expression._cron), from);
    }

    /**
     * (as above, reusing an ExecutionTime)
     */
    private static ZonedDateTime previousOccurrence(ExecutionTime executionTime, ZonedDateTime from) {
        Optional<ZonedDateTime> previous = executionTime.lastExecution(from);
        return previous.isPresent() ? previous.get() : null;
    }

    /**
     * The next execution after now (or null), e.g. for recipe use.
     * (throws IllegalArgumentException on an invalid expression or timezone)
     */
    public static DateTime nextExecution(String expression, String timeZone) {
        CompiledExpression cron = parse(expression);
        ZoneId zone = resolveTimeZone(timeZone);
        return toDateTime(nextOccurrence(cron, ZonedDateTime.now(zone)));
    }

    /**
     * The most recent execution before now (or null), e.g. for recipe use.
     * (throws IllegalArgumentException on an invalid expression or timezone)
     */
    public static DateTime previousExecution(String expression, String timeZone) {
        CompiledExpression cron = parse(expression);
        ZoneId zone = resolveTimeZone(timeZone);
        return toDateTime(previousOccurrence(cron, ZonedDateTime.now(zone)));
    }

    /**
     * A full, never-throwing summary for UI consumers — validity, description,
     * effective timezone and previous / upcoming execution times.
     */
    public static CronInfo summarize(String expression, String timeZone) {
        CronInfo info = new CronInfo();
        if (expression == null || expression.length() <= MAX_EXPRESSION_LENGTH)
            info.expression = expression;

        CompiledExpression cron;
        ZoneId zone;
        try {
            cron = parse(expression);
            zone = resolveTimeZone(timeZone);

        } catch (IllegalArgumentException exc) {
            info.error = exc.getMessage();
            return info;
        }

        info.valid = true;
        info.timeZone = zone.getId();
        info.description = describe(cron);

        ExecutionTime executionTime = ExecutionTime.forCron(cron._cron);

        ZonedDateTime now = ZonedDateTime.now(zone);
        info.previous = toDateTime(previousOccurrence(executionTime, now));

        ZonedDateTime next = nextOccurrence(executionTime, now);
        info.next = toDateTime(next);

        if (next != null) {
            DateTime[] upcoming = new DateTime[CronInfo.UPCOMING_COUNT];
            upcoming[0] = info.next;

            ZonedDateTime occurrence = next;
            for (int i = 1; i < CronInfo.UPCOMING_COUNT && occurrence != null; i++) {
                occurrence = nextOccurrence(executionTime, occurrence);
                upcoming[i] = toDateTime(occurrence);
            }
            info.upcoming = upcoming;
        }

        return info;
    }

    /**
     * (java.time to the JODATIME convention used throughout the framework)
     */
    public static DateTime toDateTime(ZonedDateTime value) {
        if (value == null)
            return null;

        long millis = value.toInstant().toEpochMilli();
        int offset = value.getOffset().getTotalSeconds() * 1000;

        try {
            DateTimeZone zone = DateTimeZone.forID(value.getZone().getId());
            if (zone.getOffset(millis) == offset)
                return new DateTime(millis, zone);

        } catch (IllegalArgumentException exc) {
            // (not a timezone that JODATIME knows)
        }

        // the JODATIME database may trail java.time; preserve the time of day using a fixed offset
        return new DateTime(millis, DateTimeZone.forOffsetMillis(offset));
    }

    /**
     * (strips the exception-class prefixes cron-utils nests into its messages)
     */
    private static String friendlyMessage(Exception exc) {
        String message = exc.getMessage();
        if (Strings.isBlank(message))
            return "could not be parsed.";

        // e.g. "Failed to parse cron expression. Value 60 not in range [0, 59]"
        return message.replace("Failed to parse cron expression. ", "")
                      .replace("cron expression contains", "expression contains")
                      .replace("Cron expression contains", "expression contains");
    }

}
