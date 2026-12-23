# The domain in words

Generated from the domain model. Do not edit.

## Booking

- **Class**: a class, always there.
- **Member**: a member, always there.
- **Booked**: date and time, always there, the time when the booking begins.
- **Cancelled**: date and time, can be missing, the time when the booking ends.

**Always true:**

- **Booked** of a booking is before **Start** of the class.
- **Cancelled** of a booking is at least 2 hours before **Start** of the class.
- For the same **Member** and the same **Class**, there is at most 1 booking that is not cancelled.
- When a booking begins, a member has at most 3 bookings that are not cancelled and are for a class that takes place later. The new one counts too.

## Class

- **Name**: text, always there, at least 1 character(s), at most 60 characters.
- **Trainer**: a trainer, always there.
- **Start**: date and time, always there, the time when the class takes place.
- **Minutes**: whole number, always there, not less than 15, not more than 180, how long the class takes.
- **Places**: whole number, always there, not less than 1, not more than 50.
- **Free places**: whole number, calculated.

A person knows a class by **Name** and **Start**.

**Free places** of a class is **Places** minus the number of its bookings that are not cancelled.

**Always true:**

- **Free places** of a class is 0 or more.
- Two classes with the same **Trainer** never take place at the same time, also not in part.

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

- A member or a receptionist or a trainer looks at the classes that take place later. Nothing changes.

**Add class**

- A receptionist does this.
- A class begins.

**Register member**

- A receptionist does this.
- A member begins.

**Change places**

- A receptionist does this to a class.
- **Places** can change. The rest stays.
