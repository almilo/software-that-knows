// The labs, from the simplest construct to the biggest. Each lab is a folder with four texts:
//   spec.md      the ordinance, as a human wrote it, and an amendment of it at the end
//   model.ttl    the knowledge model that Claude wrote from the ordinance before the amendment; the lines between
//                the markers are the fields, which the learner edits
//   amended.ttl  the model that Claude wrote from the amended ordinance: what the learner compares their own with
//   lab.md       the instructions: what the learner does in the lab
// Texts link to a field by its key: [the date of birth](field:birthDate).
import typesAmended from "./01-types/amended.ttl?raw";
import typesInstructions from "./01-types/lab.md?raw";
import typesModel from "./01-types/model.ttl?raw";
import typesSpec from "./01-types/spec.md?raw";
import constraintsAmended from "./02-constraints/amended.ttl?raw";
import constraintsInstructions from "./02-constraints/lab.md?raw";
import constraintsModel from "./02-constraints/model.ttl?raw";
import constraintsSpec from "./02-constraints/spec.md?raw";
import choicesAmended from "./03-choices/amended.ttl?raw";
import choicesInstructions from "./03-choices/lab.md?raw";
import choicesModel from "./03-choices/model.ttl?raw";
import choicesSpec from "./03-choices/spec.md?raw";
import groupsAmended from "./04-groups/amended.ttl?raw";
import groupsInstructions from "./04-groups/lab.md?raw";
import groupsModel from "./04-groups/model.ttl?raw";
import groupsSpec from "./04-groups/spec.md?raw";

export type Lab = {
  id: string;
  title: string;
  spec: string; // markup (document/parse-markup.ts)
  model: string; // Turtle
  amended: string; // Turtle
  instructions: string; // markup
};

export const labs: Lab[] = [
  {
    id: "types",
    title: "Types",
    spec: typesSpec,
    model: typesModel,
    amended: typesAmended,
    instructions: typesInstructions,
  },
  {
    id: "constraints",
    title: "Constraints",
    spec: constraintsSpec,
    model: constraintsModel,
    amended: constraintsAmended,
    instructions: constraintsInstructions,
  },
  {
    id: "choices",
    title: "Choices",
    spec: choicesSpec,
    model: choicesModel,
    amended: choicesAmended,
    instructions: choicesInstructions,
  },
  {
    id: "groups",
    title: "Groups",
    spec: groupsSpec,
    model: groupsModel,
    amended: groupsAmended,
    instructions: groupsInstructions,
  },
];
