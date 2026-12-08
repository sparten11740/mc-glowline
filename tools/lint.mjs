#!/usr/bin/env node
// node tools/lint.mjs [--root <dir>] [file...]
// Lints Glowline's sources: the files given, read under the root (default: the working directory), or else every file
// git's index holds in the working directory, read under the root, so a hook can lint a copy of what is staged. The
// rules' own planted mistakes (tools/lint/fixtures) are left out. Prints each finding as <file>:<line> <rule> <what>,
// and exits 1 when there is any.

import { execFileSync } from "node:child_process";
import { existsSync, readFileSync, realpathSync } from "node:fs";
import { join, resolve } from "node:path";
import { fileURLToPath } from "node:url";

const WIDTH = 120;
const INDENT = 4;
const MOST_NESTED = 2;
const STONECUTTER = "glowline/stonecutter.gradle.kts";
const SETTINGS = "settings.gradle.kts";
const FIXTURES = "tools/lint/fixtures/";
/** The save fixtures, which record strips under the key saved worlds hold them by, in its British spelling. */
const SAVE_FIXTURES = "glowline/src/test/resources/fixtures/";
/** The files held to American spelling: every text file of code, docs and data but this one, which lists both. */
const SPELLED = /\.(java|kts|mjs|md|json|toml|properties)$/;
const SPELLING_RULE = "tools/lint.mjs";
/** British spellings, Glowline's until 8 Dec 2026, as they start words and names or sit inside them. */
const BRITISH = new RegExp(["colour", "behaviour", "neighbour", "favour", "armour", "centre", "grey", "licence",
  "storey", "towards", "burnt", "normalis", "capitalis", "labelled", "panelled"].join("|"), "i");
/**
 * The British names Glowline keeps, as they are not its to change (docs/plan.md 11): Minecraft's and Create's own, the
 * key a strip's and a panel's color is saved under, which saved worlds hold, and the British names the ComputerCraft
 * functions answer to as well, which players' scripts may call.
 */
const KEPT_BRITISH = new RegExp(["BlockBehaviour", "updateNeighbourForOutputSignal", "create\\.api\\.behaviour",
  "\\b(?:get|set)Colours?\\b", "[\"`]colour[\"`]", "path=colour", "[{,]colour:"].join("|"), "g");
const NESTING = new Set(["if", "else", "for", "while", "do"]);
const MODIFIERS = "(?:(?:public|protected|private|static|final|abstract|sealed|non-sealed)\\s+)*";
const TYPE_DECLARATION = new RegExp(`^\\s*${MODIFIERS}(?:class|interface|enum|record|@interface)\\s+\\w`);
/** A number written or read as a save writes it, an enum's place among them, the save rule's mark. */
const NUMBER_CALL = "(?:Int|Byte|Short|Long|VarInt)\\w*\\(";
const SAVED_BY_PLACE = new RegExp(`\\b(?:put|write)${NUMBER_CALL}.*\\.ordinal\\(\\)`);
const LOADED_BY_PLACE = new RegExp(`values\\(\\)\\s*\\[.*\\b(?:get|read)${NUMBER_CALL}`);
const TOKENS = /\b(?:if|else|for|while|do|switch|try|catch|finally|synchronized|new)\b|->|[{}();]/g;

/**
 * A file's text with its strings and text blocks blanked, and its comments too unless they are kept, each line kept
 * where it was.
 */
function codeOnly(text, keepComments = false) {
  let out = "";
  let at = 0;
  const blank = (end) => {
    out += text.slice(at, end).replace(/[^\n]/g, " ");
    at = end;
  };
  const comment = (end) => {
    out += keepComments ? text.slice(at, end) : text.slice(at, end).replace(/[^\n]/g, " ");
    at = end;
  };
  while (at < text.length) {
    if (text.startsWith("//", at)) {
      const end = text.indexOf("\n", at);
      comment(end < 0 ? text.length : end);
    } else if (text.startsWith("/*", at)) {
      const end = text.indexOf("*/", at + 2);
      comment(end < 0 ? text.length : end + 2);
    } else if (text.startsWith('"""', at)) {
      const end = text.indexOf('"""', at + 3);
      blank(end < 0 ? text.length : end + 3);
    } else if (text[at] === '"' || text[at] === "'") {
      let end = at + 1;
      while (end < text.length && text[end] !== text[at] && text[end] !== "\n") {
        end += text[end] === "\\" ? 2 : 1;
      }
      blank(Math.min(end + 1, text.length));
    } else {
      out += text[at];
      at += 1;
    }
  }
  return out;
}

/**
 * The findings on one file's text, by its path from the repository's root, given the node the sources are checked in
 * for, as settings.gradle.kts names it Stonecutter's vcsVersion.
 */
export function lintText(path, text, checkedIn) {
  const findings = [];
  const found = (line, rule, what) => findings.push({ path, line, rule, what });
  const lines = text.split("\n");
  if (/\.(java|kts|mjs)$/.test(path)) {
    lines.forEach((line, index) => {
      if (line.length > WIDTH) {
        found(index + 1, "width", `${line.length} columns, more than ${WIDTH}`);
      }
      if (line.includes("\t")) {
        found(index + 1, "tabs", "a tab, where indents are spaces");
      }
    });
  }
  if (SPELLED.test(path) && !path.startsWith(SAVE_FIXTURES) && path !== SPELLING_RULE) {
    lines.forEach((line, index) => {
      const british = line.replace(KEPT_BRITISH, "").match(BRITISH);
      if (british) {
        found(index + 1, "spelling", `"${british[0]}", where Glowline spells it the American way`);
      }
    });
  }
  if (path.endsWith(".java")) {
    lintJava(text, lines, found);
  }
  if (path === STONECUTTER && !text.includes(`stonecutter active "${checkedIn}"`)) {
    found(1, "active-node", `the active node is not ${checkedIn}, the one the sources are checked in for`);
  }
  return findings;
}

/** The node the sources are checked in for, as settings.gradle.kts names it. */
export function vcsVersion(settings) {
  return settings.match(/vcsVersion = "([^"]+)"/)?.[1];
}

function lintJava(text, lines, found) {
  const code = codeOnly(text).split("\n");
  const withComments = codeOnly(text, true).split("\n");
  lines.forEach((line, index) => {
    const trimmed = line.trim();
    const indent = line.length - line.trimStart().length;
    const inTextBlock = trimmed !== "" && withComments[index].trim() === "";
    const commentGoesOn = trimmed.startsWith("*") || trimmed.startsWith("^/");
    if (trimmed && !inTextBlock && !commentGoesOn && indent % INDENT !== 0) {
      found(index + 1, "indent", `indented ${indent}, not a multiple of ${INDENT}`);
    }
  });
  code.forEach((line, index) => {
    if (SAVED_BY_PLACE.test(line) || LOADED_BY_PLACE.test(line)) {
      found(index + 1, "save-by-name", "an enum saved or loaded by its place, not its name");
    }
    if (TYPE_DECLARATION.test(line) && !documented(lines, index)) {
      found(index + 1, "javadoc", "a type without a doc comment");
    }
  });
  lintNesting(code, found);
  lintLambdas(code, found);
}

/** Whether a type declared on a line has a doc comment above it, annotations allowed between. */
function documented(lines, index) {
  let above = index - 1;
  while (above >= 0 && lines[above].trim().startsWith("@")) {
    above -= 1;
  }
  return above >= 0 && lines[above].trim().endsWith("*/");
}

/**
 * Flags a block of an if, else, for, while or do nested more than two deep in such blocks: what opens a block is the
 * last keyword or arrow outside parentheses before its brace, so a lambda in a condition or a do's while does not.
 */
function lintNesting(code, found) {
  const state = { blocks: [], opening: null, parens: 0 };
  code.forEach((line, index) => {
    for (const token of line.matchAll(TOKENS)) {
      if (opensTooDeep(state, token[0])) {
        found(index + 1, "nesting", `loops and ifs nested more than ${MOST_NESTED} deep`);
      }
    }
  });
}

/** Takes one token into the nesting's state; whether it opens a block nested too deep. */
function opensTooDeep(state, word) {
  if (word === "(" || word === ")") {
    state.parens += word === "(" ? 1 : -1;
  } else if (word === "{") {
    const nests = state.parens === 0 && NESTING.has(state.opening);
    state.blocks.push(nests);
    state.opening = null;
    return nests && state.blocks.filter(Boolean).length > MOST_NESTED;
  } else if (word === "}") {
    state.blocks.pop();
    state.opening = null;
  } else if (state.parens === 0) {
    state.opening = word === ";" ? null : word;
  }
  return false;
}

/** Flags a lambda of more than one statement handed to a call as an argument. */
function lintLambdas(code, found) {
  const text = code.join("\n");
  for (const arrow of text.matchAll(/->\s*\{/g)) {
    const before = text.slice(Math.max(0, arrow.index - 200), arrow.index);
    const argument = /[(,]\s*(?:\w+|\([\w\s,]*\))\s*$/.test(before);
    if (argument && statements(text, arrow.index + arrow[0].length - 1) > 1) {
      found(text.slice(0, arrow.index).split("\n").length, "lambda-in-call",
        "a lambda of more than one statement inside a call");
    }
  }
}

/** How many statements a block holds at its own level, from its opening brace: a for's header is not three. */
function statements(text, open) {
  const block = { depth: 0, parens: 0, count: 0 };
  for (let at = open; at < text.length; at++) {
    if (closes(block, text[at])) {
      return block.count;
    }
  }
  return block.count;
}

/** Takes one character into a block's count of statements; whether it closes the block. */
function closes(block, character) {
  const opening = "{(".indexOf(character);
  const closing = "})".indexOf(character);
  if (opening >= 0) {
    block[opening === 0 ? "depth" : "parens"] += 1;
  } else if (closing >= 0) {
    block[closing === 0 ? "depth" : "parens"] -= 1;
    return closing === 0 && block.depth === 0;
  } else if (character === ";" && block.depth === 1 && block.parens === 0) {
    block.count += 1;
  }
  return false;
}

/** The findings on files under a root, by their paths from it. */
export function lintFiles(root, paths) {
  const checkedIn = vcsVersion(readFileSync(join(root, SETTINGS), "utf8"));
  return paths.filter((path) => !path.startsWith(FIXTURES) && existsSync(join(root, path)))
    .flatMap((path) => lintText(path, readFileSync(join(root, path), "utf8"), checkedIn));
}

function main(args) {
  const rootAt = args.indexOf("--root");
  const root = resolve(rootAt >= 0 ? args[rootAt + 1] : ".");
  const given = rootAt < 0 ? args : args.filter((arg, index) => index !== rootAt && index !== rootAt + 1);
  const paths = given.length > 0 ? given
    : execFileSync("git", ["ls-files"], { encoding: "utf8" }).split("\n").filter(Boolean);
  const findings = lintFiles(root, paths);
  findings.forEach((f) => console.log(`${f.path}:${f.line} ${f.rule} ${f.what}`));
  process.exit(findings.length > 0 ? 1 : 0);
}

// Run as a script, its path as the shell named it, through any link (as macOS links /var to /private/var).
if (process.argv[1] !== undefined && realpathSync(process.argv[1]) === fileURLToPath(import.meta.url)) {
  main(process.argv.slice(2));
}
