export const size = 10;
const help = "A name in «» is the name of a value, a state or an action. ";
export const forward = (x: any) => [`${help}A reviewer checks this sentence about the application: "${x.text}" Which answer is correct for the specification?`, {
  same: "the specification agrees: it says this, or this follows from it, in other words or with more detail",
  different: "conflict: the specification gives another number, text, person, sequence, field or condition, or the sentence leaves out a part that the specification requires",
  nothing: "the specification does not say this and it does not follow from it" }];
export const backward = (x: any) => [`${help}A reviewer checks if the description of the application contains this statement of the specification (${x.where}): "${x.text}" Which answer is correct?`, {
  same: "the description agrees: it says this, or this follows from one or more of its sentences",
  different: "conflict: the description gives another number, text, person, sequence, field or condition",
  nothing: "missing: this is behaviour or a rule of the application and the description does not contain it",
  technical: "not a rule: a step of the person, a definition of a word, or a technical detail such as a primary key" }];
