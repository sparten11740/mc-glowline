#!/usr/bin/env node
// node tools/commit-msg.mjs <message file>
// Checks a commit message as Glowline writes them: a Conventional Commits subject (a type, a scope if any, a colon) of
// at most 120 characters, a blank line before any body, and body lines of at most 120 characters but for one holding a
// URL. Git's comment lines and everything below its scissors line (git commit -v) are left out, and so are the
// messages git writes itself for a merge or a revert. Prints each problem and exits 1 when there is any.

import { readFileSync, realpathSync } from "node:fs";
import { fileURLToPath } from "node:url";

const WIDTH = 120;
const TYPES = ["feat", "fix", "refactor", "perf", "test", "docs", "style", "build", "ci", "chore", "revert"];
const SUBJECT = new RegExp(`^(${TYPES.join("|")})(\\([a-z0-9.,/ -]+\\))?!?: \\S`);
const SCISSORS = /^# -+ >8 -+$/;
/** The subjects git writes itself, merging or reverting, left as git writes them. */
const GITS_OWN = /^(Merge |Revert ")/;

/** The problems with a commit message, none for one written as Glowline writes them. */
export function problems(message) {
  const lines = [];
  for (const line of message.split("\n")) {
    if (SCISSORS.test(line)) {
      break;
    }
    if (!line.startsWith("#")) {
      lines.push(line);
    }
  }
  while (lines.length > 0 && lines.at(-1).trim() === "") {
    lines.pop();
  }
  const subject = lines[0] ?? "";
  if (GITS_OWN.test(subject)) {
    return [];
  }
  const found = [];
  if (!SUBJECT.test(subject)) {
    found.push(`the subject is not "<type>(<scope>): <what>", a type one of ${TYPES.join(", ")}: "${subject}"`);
  }
  if (subject.length > WIDTH) {
    found.push(`the subject is ${subject.length} characters, more than ${WIDTH}`);
  }
  if (lines.length > 1 && lines[1].trim() !== "") {
    found.push("the line after the subject is not blank");
  }
  lines.slice(2).forEach((line, index) => {
    if (line.length > WIDTH && !/https?:\/\//.test(line)) {
      found.push(`body line ${index + 3} is ${line.length} characters, more than ${WIDTH}`);
    }
  });
  return found;
}

// Run as a script, its path as the shell named it, through any link (as macOS links /var to /private/var).
if (process.argv[1] !== undefined && realpathSync(process.argv[1]) === fileURLToPath(import.meta.url)) {
  const found = problems(readFileSync(process.argv[2], "utf8"));
  found.forEach((problem) => console.error(`commit-msg: ${problem}`));
  process.exit(found.length > 0 ? 1 : 0);
}
