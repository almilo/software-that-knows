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

- ⚠️ A car in need of service (over 5000 miles) has a planned service. **A person wrote this query. Nothing checks that the sentence says the same:**

  ```sparql
  SELECT $this WHERE { $this eu:serviceReading ?reading FILTER (?reading > 5000) FILTER NOT EXISTS { ?service eu:servicedCar $this } }
  ```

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

- **Booked** of a rental is before **Planned start**.
- ⚠️ No additional driver of an open rental is barred. **A person wrote this query. Nothing checks that the sentence says the same:**

  ```sparql
  SELECT $this WHERE { $this eu:pickedUpAt ?picked . FILTER NOT EXISTS { $this eu:returnedAt ?returned } $this eu:additionalDriver/eu:barred ?barred FILTER (?barred = true) }
  ```
- ⚠️ The renter of an open rental is not barred. **A person wrote this query. Nothing checks that the sentence says the same:**

  ```sparql
  SELECT $this WHERE { $this eu:pickedUpAt ?picked . FILTER NOT EXISTS { $this eu:returnedAt ?returned } $this eu:renter/eu:barred ?barred FILTER (?barred = true) }
  ```
- ⚠️ Each additional driver of a rental is qualified. **A person wrote this query. Nothing checks that the sentence says the same:**

  ```sparql
  SELECT $this WHERE { $this eu:additionalDriver/eu:qualified ?qualified FILTER (?qualified = false) }
  ```
- ⚠️ The renter of a rental is qualified. **A person wrote this query. Nothing checks that the sentence says the same:**

  ```sparql
  SELECT $this WHERE { $this eu:renter/eu:qualified ?qualified FILTER (?qualified = false) }
  ```
- ⚠️ A rental with a car from another country ends in the country of the car. **A person wrote this query. Nothing checks that the sentence says the same:**

  ```sparql
  SELECT $this WHERE { $this eu:pickUpBranch/eu:branchArea/eu:areaCountry ?from ; eu:rentedCar/eu:registeredIn ?home . $this eu:returnBranch/eu:branchArea/eu:areaCountry ?to FILTER (?from != ?home && ?to != ?home) }
  ```
- ⚠️ The car of an open rental belongs to the local area of the pick-up branch, if the car is not from another country. **A person wrote this query. Nothing checks that the sentence says the same:**

  ```sparql
  SELECT $this WHERE { $this eu:pickedUpAt ?picked . FILTER NOT EXISTS { $this eu:returnedAt ?returned } $this eu:pickUpBranch/eu:branchArea/eu:areaCountry ?from ; eu:rentedCar/eu:registeredIn ?home . $this eu:pickUpBranch/eu:branchArea ?area ; eu:rentedCar/eu:owner ?owner FILTER (?from = ?home && ?area != ?owner) }
  ```
- ⚠️ A return after the grace period has a late return charge. **A person wrote this query. Nothing checks that the sentence says the same:**

  ```sparql
  SELECT $this WHERE { $this eu:returnedAt ?returned ; eu:graceEnd ?grace FILTER (?returned > ?grace) FILTER NOT EXISTS { $this eu:lateCharge ?charge } }
  ```
- ⚠️ A return at another place than the return branch has a location penalty charge. **A person wrote this query. Nothing checks that the sentence says the same:**

  ```sparql
  SELECT $this WHERE { $this eu:droppedAt ?place ; eu:returnBranch ?branch FILTER (?place != ?branch) FILTER NOT EXISTS { $this eu:locationCharge ?charge } }
  ```
- ⚠️ The car of an assigned rental is stored at the pick-up branch. **A person wrote this query. Nothing checks that the sentence says the same:**

  ```sparql
  SELECT $this WHERE { $this eu:rentedCar ?car ; eu:pickUpBranch ?branch FILTER NOT EXISTS { $this eu:pickedUpAt ?picked } FILTER NOT EXISTS { ?car eu:storedAt ?branch } }
  ```
- ⚠️ A rental with points is booked at least 5 days before its planned start. **A person wrote this query. Nothing checks that the sentence says the same:**

  ```sparql
  SELECT $this WHERE { $this eu:payment ?payment ; eu:bookedAt ?booked ; eu:plannedStart ?start FILTER (?payment = "points" && ?booked > ?start - "P5D"^^xsd:dayTimeDuration) }
  ```
- ⚠️ The renter of a rental with points is a club member. **A person wrote this query. Nothing checks that the sentence says the same:**

  ```sparql
  SELECT $this WHERE { $this eu:payment ?payment ; eu:renter/eu:clubMember ?member FILTER (?payment = "points" && ?member = false) }
  ```
- ⚠️ A rental takes at most 90 days. **A person wrote this query. Nothing checks that the sentence says the same:**

  ```sparql
  SELECT $this WHERE { $this eu:plannedStart ?start ; eu:plannedEnd ?end FILTER (?end > ?start + "P90D"^^xsd:dayTimeDuration) }
  ```
- ⚠️ Two rentals of one renter do not overlap. **A person wrote this query. Nothing checks that the sentence says the same:**

  ```sparql
  SELECT $this WHERE { $this eu:renter ?renter ; eu:plannedStart ?start ; eu:plannedEnd ?end . ?other eu:renter ?renter ; eu:plannedStart ?otherStart ; eu:plannedEnd ?otherEnd FILTER (?other != $this && ?start < ?otherEnd && ?otherStart < ?end) }
  ```
- ⚠️ An open rental with a car in need of service or repair has a car exchange. **A person wrote this query. Nothing checks that the sentence says the same:**

  ```sparql
  SELECT $this WHERE { $this eu:pickedUpAt ?picked . FILTER NOT EXISTS { $this eu:returnedAt ?returned } $this eu:rentedCar/eu:serviceReading ?reading ; eu:rentedCar/eu:needsRepair ?repair FILTER (?reading > 5000 || ?repair = true) FILTER NOT EXISTS { $this eu:exchangedAt ?exchanged } }
  ```
- ⚠️ The planned pick-up of an advance rental is after its booking. **A person wrote this query. Nothing checks that the sentence says the same:**

  ```sparql
  SELECT $this WHERE { $this eu:mode ?mode ; eu:bookedAt ?booked ; eu:plannedStart ?start FILTER (?mode = "advance" && ?booked >= ?start) }
  ```
- ⚠️ An open rental is charged to a credit card of its renter. **A person wrote this query. Nothing checks that the sentence says the same:**

  ```sparql
  SELECT $this WHERE { $this eu:pickedUpAt ?picked . FILTER NOT EXISTS { $this eu:returnedAt ?returned } FILTER NOT EXISTS { $this eu:renter ?renter ; eu:chargedTo ?card . ?card eu:cardOwner ?renter } }
  ```
- ⚠️ The charge of a rental is in the currency of the country of its pick-up branch. **A person wrote this query. Nothing checks that the sentence says the same:**

  ```sparql
  SELECT $this WHERE { $this eu:chargeCurrency ?currency ; eu:pickUpBranch/eu:branchArea/eu:areaCountry/eu:countryCurrency ?business FILTER (?currency != ?business) }
  ```

## Service

- **Car**: a car, always there.
- **Planned for**: date and time, always there.

## Transfer

- **Car**: a car, always there.
- **Drop-off branch**: a branch, always there.
- **International return**: boolean, always there.

**Always true:**

- ⚠️ An international return goes to the country of the car. **A person wrote this query. Nothing checks that the sentence says the same:**

  ```sparql
  SELECT $this WHERE { $this eu:internationalReturn ?international ; eu:dropOffBranch/eu:branchArea/eu:areaCountry ?to ; eu:transferredCar/eu:registeredIn ?home FILTER (?international = true && ?to != ?home) }
  ```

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
