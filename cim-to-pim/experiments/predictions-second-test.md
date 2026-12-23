# The predictions for the second test (Return Book, Add Pet)

Written before the runs. Decisions that the frozen conventions do not cover:
- Return Book: R1 an activity that ends a thing (conv. 2 only covers "begins"); R2 the object must be in a state (active); R3 only the performer named by the object.
- Pet Clinic: P1 values that a person enters (conv. 2 only knows object, performer, time); P2 no sign-in (conv. 3 and 4 assume accounts); P3 a rule about the day of the action, which SHACL cannot state (conv. 5 says: do not write rules again).
- Expected: Return Book passes from general knowledge of the agent. Pet Clinic is at risk on P2 and P3.
