# The domain in words

Generated from the domain model. Do not edit.

## Booking

- **Class**: a class, always there.
- **Member**: a member, always there.
- **Booked**: date and time, always there, the time when the booking begins.
- **Cancelled**: date and time, can be missing, the time when the booking ends.

**Always true:**

- For the same **Member** and the same **Class**, there is at most 1 booking that is not cancelled.
- ⚠️ A booking begins before its class starts. **A person wrote this query. Nothing checks that the sentence says the same:**

  ```sparql
  SELECT $this ?className WHERE { $this gym:bookedAt ?at ; gym:gymClass/gym:startsAt ?start ; gym:gymClass/gym:className ?className FILTER (?at >= ?start) }
  ```
- ⚠️ A booking is cancelled two hours before its class starts, or earlier. **A person wrote this query. Nothing checks that the sentence says the same:**

  ```sparql
  SELECT $this ?className WHERE { $this gym:cancelledAt ?at ; gym:gymClass/gym:startsAt ?start ; gym:gymClass/gym:className ?className FILTER (?at > ?start - "PT2H"^^xsd:dayTimeDuration) }
  ```
- ⚠️ At the time of a booking, the member has at most 3 bookings of classes that have not started, with this one. **A person wrote this query. Nothing checks that the sentence says the same:**

  ```sparql
  SELECT $this WHERE { $this gym:member ?member ; gym:bookedAt ?at . ?one gym:member ?member ; gym:bookedAt ?booked ; gym:gymClass/gym:startsAt ?start .
      FILTER (?booked <= ?at) FILTER (?start > ?at) FILTER NOT EXISTS { $this gym:cancelledAt ?time } FILTER NOT EXISTS { ?one gym:cancelledAt ?oneTime } } GROUP BY $this HAVING (COUNT(?one) > 3)
  ```

## Class

- **Name**: text, always there, at least 1 character(s), at most 60 characters.
- **Trainer**: a trainer, always there.
- **Start**: date and time, always there.
- **Minutes**: whole number, always there, not less than 15, not more than 180.
- **Places**: whole number, always there, not less than 1, not more than 50.
- **Free places**: whole number, calculated.

A person knows a class by **Name** and **Start**.

**Free places** of a class is **Places** minus the number of its bookings that are not cancelled.

**Always true:**

- **Free places** of a class is 0 or more.
- ⚠️ A trainer gives one class at a time. **A person wrote this query. Nothing checks that the sentence says the same:**

  ```sparql
  SELECT $this WHERE { $this gym:trainer ?trainer ; gym:startsAt ?start ; gym:minutes ?minutes . ?other gym:trainer ?trainer ; gym:startsAt ?otherStart ; gym:minutes ?otherMinutes .
      FILTER (?other != $this) FILTER (?start < ?otherStart + STRDT(CONCAT("PT", STR(?otherMinutes), "M"), xsd:dayTimeDuration)) FILTER (?otherStart < ?start + STRDT(CONCAT("PT", STR(?minutes), "M"), xsd:dayTimeDuration)) }
  ```

## Member

- **Name**: text, always there, at least 1 character(s), at most 100 characters.
- **Email**: text, always there, at least 3 character(s), at most 100 characters.

A person knows a member by **Name**. Two members never have the same **Email**.
## Trainer

- **Trainer**: text, always there, at least 1 character(s), at most 100 characters.

A person knows a trainer by **Trainer**.
## Receptionist

The model says nothing more about a receptionist.

## What people do

**Book**

- A member does this to a class.
- A booking begins.

**Cancel**

- A member does this to a booking.
- Only the person who is **Member** of the booking can do it.
- The booking ends. It stays as history.

**Find a member**

- A receptionist looks at the members. Nothing changes.

**Look at the classes**

- A member or a receptionist or a trainer looks at the classes. Nothing changes.

**Add class**

- A receptionist does this.
- A class begins.

**Register member**

- A receptionist does this.
- A member begins.

**Change places**

- A receptionist does this to a class.
- **Places** can change. The rest stays.
