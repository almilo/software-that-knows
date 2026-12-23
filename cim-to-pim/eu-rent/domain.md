# The domain in words

Generated from the domain model. Do not edit.

## Branch

- **Branch**: text, always there, at least 1 character(s), at most 100 characters.
- **Local area**: a local area, always there.

A person knows a branch by **Branch**.
## Car

- **Plate**: text, always there, at least 1 character(s), at most 100 characters.
- **Car group**: a car group, always there.
- **Registered in**: a country, always there.
- **Owner**: a local area, always there.
- **Stored at**: a branch, can be missing.
- **Miles since the last service**: whole number, always there, not less than 0, not more than 5500.
- **Needs repair**: boolean, always there.

A person knows a car by **Plate**. Two cars never have the same **Plate**.

**Always true:**

- For each car: if **Miles since the last service** is 5001 or more, then there is a service with this car as its **Car**.

## Car group

- **Car group**: text, always there, at least 1 character(s), at most 100 characters.

A person knows a car group by **Car group**.
## Country

- **Country**: text, always there, at least 1 character(s), at most 100 characters.
- **Currency**: text, always there, at least 1 character(s), at most 100 characters.

## Credit card

- **Owner**: a driver, always there.

## Driver

- **Name**: text, always there, at least 1 character(s), at most 100 characters.
- **Qualified**: boolean, always there.
- **Barred**: boolean, always there.
- **Club member**: boolean, always there.

A person knows a driver by **Name**.
## Local area

- **Local area**: text, always there, at least 1 character(s), at most 100 characters.
- **Country**: a country, always there.

## Rental

- **Renter**: a driver, always there.
- **Additional driver**: a driver, can be missing, can have several.
- **Car group**: a car group, always there.
- **Pick-up branch**: a branch, always there.
- **Return branch**: a branch, always there.
- **Mode**: text, always there, at least 1 character(s), at most 100 characters.
- **Payment**: text, always there, at least 1 character(s), at most 100 characters.
- **Currency of the charge**: text, always there, at least 1 character(s), at most 100 characters.
- **Charged to**: a credit card, can be missing.
- **Booked**: date and time, always there, the time when the rental begins.
- **Planned start**: date and time, always there.
- **Planned end**: date and time, always there.
- **End of the grace period**: date and time, can be missing.
- **Car**: a car, can be missing.
- **Picked up**: date and time, can be missing.
- **Returned**: date and time, can be missing, the time when the rental ends.
- **Dropped at**: a branch, can be missing.
- **Late return charge**: whole number, can be missing.
- **Location penalty charge**: whole number, can be missing.
- **Car exchanged**: date and time, can be missing.

**Always true:**

- For each rental: if **Picked up** is there and **Returned** is missing, then **Barred** of each **Additional driver** is no.
- For each rental: if **Picked up** is there and **Returned** is missing, then **Barred** of the **Renter** is no.
- For each rental: **Qualified** of each **Additional driver** is yes.
- For each rental: **Qualified** of the **Renter** is yes.
- For each rental: if **Country** of the local area of the **Pick-up branch** is different from **Registered in** of the car, then **Country** of the local area of the **Return branch** is the same as **Registered in** of the car.
- For each rental: if **Picked up** is there, **Returned** is missing and **Country** of the local area of the **Pick-up branch** is the same as **Registered in** of the car, then **Owner** of the car is the same as **Local area** of the **Pick-up branch**.
- For each rental: if **End of the grace period** is before **Returned**, then **Late return charge** is there.
- For each rental: if **Dropped at** is different from **Return branch**, then **Location penalty charge** is there.
- For each rental: if **Picked up** is missing, then **Stored at** of the car is the same as **Pick-up branch**.
- For each rental: if **Payment** is "points", then **Booked** is at least 5 days before **Planned start**.
- For each rental: if **Payment** is "points", then **Club member** of the **Renter** is yes.
- **Booked** of a rental is before **Planned start**.
- For each rental: if **Picked up** is there, **Returned** is missing and **Needs repair** of the car is yes, then **Car exchanged** is there.
- For each rental: if **Picked up** is there, **Returned** is missing and **Miles since the last service** of the car is 5001 or more, then **Car exchanged** is there.
- For each rental: if **Mode** is "advance", then **Booked** is before **Planned start**.
- For each rental: if **Picked up** is there and **Returned** is missing, then **Charged to** is there.
- For each rental: if **Picked up** is there and **Returned** is missing, then **Owner** of the credit card is the same as **Renter**.
- For each rental: **Currency of the charge** is the same as **Currency** of the country of the local area of the **Pick-up branch**.
- ⚠️ A rental takes at most 90 days. **A person wrote this query. Nothing checks that the sentence says the same:**

  ```sparql
  SELECT $this WHERE { $this eu:plannedStart ?start ; eu:plannedEnd ?end FILTER (?end > ?start + "P90D"^^xsd:dayTimeDuration) }
  ```
- ⚠️ Two rentals of one renter do not overlap. **A person wrote this query. Nothing checks that the sentence says the same:**

  ```sparql
  SELECT $this WHERE { $this eu:renter ?renter ; eu:plannedStart ?start ; eu:plannedEnd ?end . ?other eu:renter ?renter ; eu:plannedStart ?otherStart ; eu:plannedEnd ?otherEnd FILTER (?other != $this && ?start < ?otherEnd && ?otherStart < ?end) }
  ```

## Service

- **Car**: a car, always there.
- **Planned for**: date and time, always there.

## Transfer

- **Car**: a car, always there.
- **Drop-off branch**: a branch, always there.
- **International return**: boolean, always there.

**Always true:**

- For each transfer: if **International return** is yes, then **Country** of the local area of the branch is the same as **Registered in** of the car.

## Employee

The model says nothing more about an employee.

## What people do

**Assign a car**

- An employee does this to a rental.
- **Car** can change. The rest stays.

**Book**

- A driver does this.
- A rental begins.

**Return**

- A driver does this to a rental.
- Only the person who is **Renter** of the rental can do it.
- The rental ends. It stays as history.
