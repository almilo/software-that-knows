# Blood donors: rules of a law

[Directive 2004/33/EC, Annex III](https://www.legislation.gov.uk/eudr/2004/33/annex/III) says who can give blood in the EU. The scope was
fixed before the text was opened: **every** rule of part 1 (acceptance) and part 2.2 (temporary deferral), in its sequence and in our
words. One row of a table is one rule. This is a test of a model, not medical advice.

The predictions were written before the model, with the vocabularies and the programs of commit 0b22c8c ("if ... then"), which stay as they are.
**terms**: the terms of the vocabularies. **query**: a person writes a query in the domain model. **no**: nothing that can be checked.

The model keeps the history of a donor: illnesses, stays, exposures, vaccinations, pregnancies and treatments are things of their own, because
a donor can have several of each.

| Id | Rule | Prediction | Why |
|---|---|---|---|
| B1 | A donation against the criteria, authorised as an exception, is documented. | terms | |
| B2 | A donor is at least 17 years old. | query | years |
| B3 | A donor of 17 is an adult by law, or the parents agree in writing. | query | years |
| B4 | A first donation after 60 needs a physician. | query | years, and no earlier donation |
| B5 | A donation after 65 needs a permission of a physician from the last year. | query | years, and another thing |
| B6 | The body weight is at least 50 kg. | terms | |
| B7 | Haemoglobin of women: at least 125 g/l (whole blood and cells). | terms | |
| B8 | Haemoglobin of men: at least 135 g/l (whole blood and cells). | terms | |
| B9 | Protein for apheresis plasma: at least 60 g/l. | terms | |
| B10 | The protein of a donor of apheresis plasma is analysed at least once a year. | query | years, and another thing |
| B11 | Platelets for apheresis platelets: at least 150. | terms | |
| B12 | After an infectious illness: 2 weeks from the recovery. | query | another thing of the same donor |
| B13 | Brucellosis (*): 2 years. | query | the same, and years |
| B14 | Osteomyelitis: 2 years. | query | the same |
| B15 | Q fever (*): 2 years. | query | the same |
| B16 | Syphilis (*): 1 year. | query | the same |
| B17 | Toxoplasmosis (*): 6 months. | query | the same |
| B18 | Tuberculosis: 2 years. | query | the same |
| B19 | Rheumatic fever: 2 years, unless there is a chronic heart disease. | query | the same |
| B20 | Fever: 2 weeks. | query | another thing of the same donor |
| B21 | Flu-like illness: 2 weeks. | query | another thing of the same donor |
| B22 | Lived in a malarial area as a small child (*): 3 years from the last visit, 4 months with a negative test. | query | months, and another thing |
| B23 | Malaria (*): 3 years. | query | as B13 |
| B24 | After malaria (*), a donation always needs a negative test. | query | another thing of the same donor |
| B25 | Other visitors of a malarial area (*): 6 months, unless a test is negative. | query | months, and another thing |
| B26 | A fever without diagnosis after such a visit (*): 3 years, 4 months with a negative test. | query | months, and another thing |
| B27 | West Nile Virus area (*): 28 days, unless a test is negative. | query | another thing of the same donor |
| B28 | Endoscopy, tattoo, transfusion and others: 6 months, 4 months with a negative test. | query | months, and another thing |
| B29 | Behaviour with a risk: a period "determined by the disease in question". | no | the law gives no limit |
| B30 | Vaccine with attenuated viruses or bacteria: 4 weeks. | query | another thing of the same donor |
| B31 | Inactivated vaccine: no deferral if well. | no | a permission without a limit |
| B32 | Toxoids: no deferral if well. | no | the same |
| B33 | Hepatitis A or B vaccine: no deferral if well and not exposed. | no | the same |
| B34 | Rabies vaccine: no deferral if well and not exposed. | no | the same |
| B35 | Rabies vaccine after an exposure: 1 year. | query | years, and another thing |
| B36 | Tick-borne encephalitis vaccine: no deferral if well and not exposed. | no | the same as B31 |
| B37 | Pregnancy: 6 months, except in exceptional circumstances. | query | months, and another thing |
| B38 | Minor surgery: 1 week. | query | another thing of the same donor |
| B39 | Small dental treatment: until the next day. | query | another thing of the same donor |
| B40 | Medication: "based on the nature of the prescribed medicine". | no | the law gives no limit |

(*) Not for plasma that is used only for fractionation. Part 1 and part 2.2 are not for a donor who gives blood for himself or herself (autologous).

Prediction: 6 with terms, 27 with a query, 7 not.

How we read the text: "over 60" begins with the 61st birthday, and "over 65" with the 66th. The infections and their periods are data (a table), as in the law.

## Results

| | Rules | |
|---|---|---|
| Terms | 6 of 40 | B1, B6, B7, B8, B9, B11. Each of them needs `rul:if`, so none fitted before. |
| A query by hand | 27 of 40 | 18 queries. The infections are a table in the data, so 3 queries (B12) have 12 rules. |
| Not | 7 of 40 | as predicted, not tried |

The prediction was right for the 33 rules that were tried. [`cases.tsv`](cases.tsv) has 98 changes of a correct state, written before the model.
In the first run 97 were right. The other one was an error of the case: it gave an illness to a person who is not in the data. Two things in
the cases were changed after the freeze: that person, and the name of the expected rule for B13 to B21, B23 and B26, which are in the query of B12.

What the terms do not have:

- **Another thing of the same person, in a period before.** 25 of the 27 rules: "no illness, stay, vaccination ... of this donor in the
  last so many days". The paths of a rule go from a donation to its donor, but not from there to the illnesses of the donor.
- **Months and years.** `rul:byMinutes` has minutes only, and a month has no fixed number of them.

Limits: the same person split the text into rules, and wrote the model, the cases and the programs. The generated queries of this test have only the
cases as a check. No application was built.
