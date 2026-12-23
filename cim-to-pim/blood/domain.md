# The domain in words

Generated from the domain model. Do not edit.

## Component

- **Component**: text, always there.
- **Has blood cells**: boolean, always there.

## Donation

- **Donor**: a donor, always there.
- **Component**: a component, always there.
- **Given**: date and time, always there.
- **For the donor**: boolean, always there.
- **Exceptional**: boolean, always there.
- **Documentation of the exception**: text, can be missing.
- **Only for fractionation**: boolean, always there.
- **Body weight**: whole number, always there.
- **Haemoglobin**: whole number, always there.
- **Protein**: whole number, can be missing.
- **Platelets**: whole number, can be missing.
- **Consent of the parents**: boolean, can be missing.
- **A physician agrees**: boolean, can be missing.
- **Malaria test negative**: boolean, can be missing.
- **West Nile Virus test negative**: boolean, can be missing.
- **Hepatitis C test negative**: boolean, can be missing.

**Always true:**

- For each donation: if **Exceptional** is yes, then **Documentation of the exception** is there.
- For each donation: if **For the donor** is no, **Exceptional** is no and **Component** of the component is "apheresis platelets", then **Platelets** is 150 or more.
- For each donation: if **For the donor** is no and **Exceptional** is no, then **Body weight** is 50 or more.
- For each donation: if **For the donor** is no, **Exceptional** is no, **Has blood cells** of the component is yes and **Sex** of the donor is "female", then **Haemoglobin** is 125 or more.
- For each donation: if **For the donor** is no, **Exceptional** is no, **Has blood cells** of the component is yes and **Sex** of the donor is "male", then **Haemoglobin** is 135 or more.
- For each donation: if **For the donor** is no, **Exceptional** is no and **Component** of the component is "apheresis plasma", then **Protein** is 60 or more.
- ⚠️ The protein of a donor of apheresis plasma was analysed in the last year. **A person wrote this query. Nothing checks that the sentence says the same:**

  ```sparql
  SELECT $this WHERE { $this bd:donor ?donor ; bd:givenAt ?at ; bd:autologous false . $this bd:exceptional false . $this bd:component/bd:componentName "apheresis plasma" FILTER NOT EXISTS { ?analysis bd:analysedDonor ?donor ; bd:analysedAt ?analysed FILTER (?analysed <= ?at && ?analysed >= ?at - "P12M"^^xsd:yearMonthDuration) } }
  ```
- ⚠️ After an illness, a donor waits the days that its infection has. **A person wrote this query. Nothing checks that the sentence says the same:**

  ```sparql
  SELECT $this WHERE { $this bd:donor ?donor ; bd:givenAt ?at ; bd:autologous false . ?illness bd:patient ?donor ; bd:infection ?infection ; bd:startedAt ?started . FILTER (?started <= ?at) FILTER NOT EXISTS { ?infection bd:exempt true . $this bd:onlyFractionation true } ?illness bd:recoveredAt ?recovered . ?infection bd:deferDays ?days FILTER (?recovered <= ?at && ?recovered > ?at - STRDT(CONCAT("P", STR(?days), "D"), xsd:dayTimeDuration)) }
  ```
- ⚠️ A donor is not ill. **A person wrote this query. Nothing checks that the sentence says the same:**

  ```sparql
  SELECT $this WHERE { $this bd:donor ?donor ; bd:givenAt ?at ; bd:autologous false . ?illness bd:patient ?donor ; bd:infection ?infection ; bd:startedAt ?started . FILTER (?started <= ?at) FILTER NOT EXISTS { ?infection bd:exempt true . $this bd:onlyFractionation true } FILTER NOT EXISTS { ?illness bd:recoveredAt ?recovered FILTER (?recovered <= ?at) } }
  ```
- ⚠️ After an illness, a donor waits the months that its infection has, or fewer with a negative test. A chronic heart disease has another rule. **A person wrote this query. Nothing checks that the sentence says the same:**

  ```sparql
  SELECT $this WHERE { $this bd:donor ?donor ; bd:givenAt ?at ; bd:autologous false . ?illness bd:patient ?donor ; bd:infection ?infection ; bd:startedAt ?started . FILTER (?started <= ?at) FILTER NOT EXISTS { ?infection bd:exempt true . $this bd:onlyFractionation true } ?illness bd:recoveredAt ?recovered . ?infection bd:deferMonths ?months FILTER (?recovered <= ?at && ?recovered > ?at - STRDT(CONCAT("P", STR(?months), "M"), xsd:yearMonthDuration)) FILTER NOT EXISTS { ?illness bd:chronicHeartDisease true } FILTER NOT EXISTS { $this bd:malariaTestNegative true . ?infection bd:monthsIfNegative ?few FILTER (?recovered <= ?at - STRDT(CONCAT("P", STR(?few), "M"), xsd:yearMonthDuration)) } }
  ```
- ⚠️ A donor is at least 17 years old. **A person wrote this query. Nothing checks that the sentence says the same:**

  ```sparql
  SELECT $this WHERE { $this bd:donor ?donor ; bd:givenAt ?at ; bd:autologous false . $this bd:exceptional false . ?donor bd:birthDate ?birth FILTER (?at < ?birth + "P17Y"^^xsd:yearMonthDuration) }
  ```
- ⚠️ Who lived in a malarial area as a small child waits 3 years after the last visit, or 4 months with a negative test. **A person wrote this query. Nothing checks that the sentence says the same:**

  ```sparql
  SELECT $this WHERE { $this bd:donor ?donor ; bd:givenAt ?at ; bd:autologous false . $this bd:onlyFractionation false . ?donor bd:malarialChildhood true . ?stay bd:visitor ?donor ; bd:risk "malaria" ; bd:arrivedAt ?arrived . OPTIONAL { ?stay bd:leftAt ?end } FILTER (?arrived <= ?at) BIND (COALESCE(?end, ?at) AS ?left) FILTER (?left > ?at - "P36M"^^xsd:yearMonthDuration) FILTER NOT EXISTS { $this bd:malariaTestNegative true FILTER (?left <= ?at - "P4M"^^xsd:yearMonthDuration) } }
  ```
- ⚠️ After malaria, a donation needs a negative test. **A person wrote this query. Nothing checks that the sentence says the same:**

  ```sparql
  SELECT $this WHERE { $this bd:donor ?donor ; bd:givenAt ?at ; bd:autologous false . $this bd:onlyFractionation false . ?illness bd:patient ?donor ; bd:infection/bd:infectionName "Malaria" ; bd:startedAt ?started FILTER (?started <= ?at) FILTER NOT EXISTS { $this bd:malariaTestNegative true }  }
  ```
- ⚠️ Other visitors of a malarial area wait 6 months, or have a negative test. **A person wrote this query. Nothing checks that the sentence says the same:**

  ```sparql
  SELECT $this WHERE { $this bd:donor ?donor ; bd:givenAt ?at ; bd:autologous false . $this bd:onlyFractionation false . ?donor bd:malarialChildhood false . ?stay bd:visitor ?donor ; bd:risk "malaria" ; bd:arrivedAt ?arrived . OPTIONAL { ?stay bd:leftAt ?end } FILTER (?arrived <= ?at) BIND (COALESCE(?end, ?at) AS ?left) FILTER (?left > ?at - "P6M"^^xsd:yearMonthDuration) FILTER NOT EXISTS { $this bd:malariaTestNegative true }  }
  ```
- ⚠️ Visitors of a West Nile Virus area wait 28 days, or have a negative test. **A person wrote this query. Nothing checks that the sentence says the same:**

  ```sparql
  SELECT $this WHERE { $this bd:donor ?donor ; bd:givenAt ?at ; bd:autologous false . $this bd:onlyFractionation false . ?stay bd:visitor ?donor ; bd:risk "West Nile Virus" ; bd:arrivedAt ?arrived . OPTIONAL { ?stay bd:leftAt ?end } FILTER (?arrived <= ?at) BIND (COALESCE(?end, ?at) AS ?left) FILTER (?left > ?at - "P28D"^^xsd:dayTimeDuration) FILTER NOT EXISTS { $this bd:westNileTestNegative true } }
  ```
- ⚠️ After an exposure to a risk, a donor waits 6 months, or 4 months with a negative test. A sterile acupuncture is no risk. **A person wrote this query. Nothing checks that the sentence says the same:**

  ```sparql
  SELECT $this WHERE { $this bd:donor ?donor ; bd:givenAt ?at ; bd:autologous false . ?exposure bd:exposedDonor ?donor ; bd:exposedAt ?exposed FILTER (?exposed <= ?at && ?exposed > ?at - "P6M"^^xsd:yearMonthDuration) FILTER NOT EXISTS { ?exposure bd:exposure "acupuncture" ; bd:sterileByQualified true } FILTER NOT EXISTS { $this bd:hepatitisCTestNegative true FILTER (?exposed <= ?at - "P4M"^^xsd:yearMonthDuration) } }
  ```
- ⚠️ A donor of 17 is an adult by law, or the parents agree in writing. **A person wrote this query. Nothing checks that the sentence says the same:**

  ```sparql
  SELECT $this WHERE { $this bd:donor ?donor ; bd:givenAt ?at ; bd:autologous false . $this bd:exceptional false . ?donor bd:birthDate ?birth ; bd:minorByLaw true FILTER (?at < ?birth + "P18Y"^^xsd:yearMonthDuration && !(?at < ?birth + "P17Y"^^xsd:yearMonthDuration)) FILTER NOT EXISTS { $this bd:parentalConsent true } }
  ```
- ⚠️ After an attenuated vaccine, a donor waits 4 weeks. **A person wrote this query. Nothing checks that the sentence says the same:**

  ```sparql
  SELECT $this WHERE { $this bd:donor ?donor ; bd:givenAt ?at ; bd:autologous false . ?vaccination bd:vaccinated ?donor ; bd:vaccine "attenuated" ; bd:vaccinatedAt ?when FILTER (?when <= ?at && ?when > ?at - "P28D"^^xsd:dayTimeDuration) }
  ```
- ⚠️ After a rabies vaccine because of an exposure, a donor waits 1 year. **A person wrote this query. Nothing checks that the sentence says the same:**

  ```sparql
  SELECT $this WHERE { $this bd:donor ?donor ; bd:givenAt ?at ; bd:autologous false . ?vaccination bd:vaccinated ?donor ; bd:vaccine "rabies" ; bd:afterExposure true ; bd:vaccinatedAt ?when FILTER (?when <= ?at && ?when > ?at - "P12M"^^xsd:yearMonthDuration) }
  ```
- ⚠️ After a pregnancy, a donor waits 6 months, or a physician agrees to an exception. **A person wrote this query. Nothing checks that the sentence says the same:**

  ```sparql
  SELECT $this WHERE { $this bd:donor ?donor ; bd:givenAt ?at ; bd:autologous false . ?pregnancy bd:mother ?donor ; bd:pregnantFrom ?from . OPTIONAL { ?pregnancy bd:pregnancyEndedAt ?over } FILTER (?from <= ?at && COALESCE(?over, ?at) > ?at - "P6M"^^xsd:yearMonthDuration) FILTER NOT EXISTS { $this bd:exceptional true ; bd:physicianAgrees true } }
  ```
- ⚠️ After minor surgery, a donor waits 1 week. **A person wrote this query. Nothing checks that the sentence says the same:**

  ```sparql
  SELECT $this WHERE { $this bd:donor ?donor ; bd:givenAt ?at ; bd:autologous false . ?treatment bd:treatedDonor ?donor ; bd:treatment "minor surgery" ; bd:treatedAt ?when FILTER (?when <= ?at && ?when > ?at - "P7D"^^xsd:dayTimeDuration) }
  ```
- ⚠️ After a small dental treatment, a donor waits until the next day. **A person wrote this query. Nothing checks that the sentence says the same:**

  ```sparql
  SELECT $this WHERE { $this bd:donor ?donor ; bd:givenAt ?at ; bd:autologous false . ?treatment bd:treatedDonor ?donor ; bd:treatment "dental" ; bd:treatedAt ?when FILTER (?when <= ?at && SUBSTR(STR(?when), 1, 10) = SUBSTR(STR(?at), 1, 10)) }
  ```
- ⚠️ A first donation after 60 needs a physician. **A person wrote this query. Nothing checks that the sentence says the same:**

  ```sparql
  SELECT $this WHERE { $this bd:donor ?donor ; bd:givenAt ?at ; bd:autologous false . $this bd:exceptional false . ?donor bd:birthDate ?birth FILTER (!(?at < ?birth + "P61Y"^^xsd:yearMonthDuration)) FILTER NOT EXISTS { ?other bd:donor ?donor ; bd:givenAt ?before FILTER (?before < ?at) } FILTER NOT EXISTS { $this bd:physicianAgrees true } }
  ```
- ⚠️ A donation after 65 needs a permission of a physician from the last year. **A person wrote this query. Nothing checks that the sentence says the same:**

  ```sparql
  SELECT $this WHERE { $this bd:donor ?donor ; bd:givenAt ?at ; bd:autologous false . $this bd:exceptional false . ?donor bd:birthDate ?birth FILTER (!(?at < ?birth + "P66Y"^^xsd:yearMonthDuration)) FILTER NOT EXISTS { ?permission bd:permitted ?donor ; bd:permittedAt ?permitted FILTER (?permitted <= ?at && ?permitted >= ?at - "P12M"^^xsd:yearMonthDuration) } }
  ```

## Donor

- **Name**: text, always there.
- **Sex**: text, always there.
- **Date of birth**: date and time, always there.
- **Minor by law**: boolean, always there.
- **Lived in a malarial area as a small child**: boolean, always there.

## Exposure

- **Donor**: a donor, always there.
- **Exposure**: text, always there.
- **Exposed**: date and time, always there.
- **Sterile, by a qualified person**: boolean, can be missing.

## Illness

- **Donor**: a donor, always there.
- **Infection**: an infection, always there.
- **Started**: date and time, always there.
- **Recovered**: date and time, can be missing.
- **Chronic heart disease**: boolean, can be missing.

## Infection

- **Infection**: text, always there.
- **Days to wait**: whole number, can be missing.
- **Months to wait**: whole number, can be missing.
- **Months to wait with a negative test**: whole number, can be missing.
- **Not for fractionation**: boolean, always there.

## Permission

- **Donor**: a donor, always there.
- **Permitted**: date and time, always there.

## Pregnancy

- **Donor**: a donor, always there.
- **Began**: date and time, always there.
- **Ended**: date and time, can be missing.

## Protein analysis

- **Donor**: a donor, always there.
- **Analysed**: date and time, always there.

## Stay

- **Donor**: a donor, always there.
- **Risk of the area**: text, always there.
- **Arrived**: date and time, always there.
- **Left**: date and time, can be missing.

## Treatment

- **Donor**: a donor, always there.
- **Treatment**: text, always there.
- **Treated**: date and time, always there.

## Vaccination

- **Donor**: a donor, always there.
- **Vaccine**: text, always there.
- **Vaccinated**: date and time, always there.
- **After an exposure**: boolean, always there.

## What people do
