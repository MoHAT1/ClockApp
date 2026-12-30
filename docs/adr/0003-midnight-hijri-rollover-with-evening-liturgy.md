# Advance Hijri Date at 12:00 AM midnight while honoring Shia Liturgical Nights after Maghrib

We advance the displayed Hijri Date and standard Religious Occasions at 12:00 AM local midnight rather than at Maghrib, while still running evening Scheduled Du'as (such as Du'a Kumayl on Thursday evening and Du'a al-Tawassul on Tuesday evening) and surfacing a `الليلة:` preview label for major night occasions (such as Layali al-Qadr) after Maghrib. Although classical Islamic jurisprudence begins the lunar day at Maghrib, wall-clock viewers expect the calendar date itself to flip at midnight; separating the civil-midnight date display from the post-Maghrib Liturgical Night avoids date confusion while keeping Shia evening worship authentic.

## Considered Options

- **Maghrib rollover for everything**: Rejected because advancing the displayed calendar day before midnight creates confusion on a household wall clock.
- **Strict 12:00 AM rollover for Du'as and nights too**: Rejected because it would misplace Thursday-evening Du'a Kumayl, Tuesday-evening Du'a al-Tawassul, and Layali al-Qadr onto the wrong night.

## Consequences

- Date/occasion lookup and Du'a scheduling intentionally use two distinct day boundaries: civil midnight for `Hijri Date` and daytime `Religious Occasions`, and post-Maghrib `Liturgical Night` for evening `Scheduled Du'as` and night-occasion previews. Do not "fix" this apparent asymmetry.
