
"use strict";

const fs = require("node:fs");
const path = require("node:path");

const INDEX_PATH = path.join(
  __dirname,
  "..",
  "retrieval_index.json"
);

const STOPWORDS = new Set([
  "the", "is", "are", "what", "how", "where",
  "when", "why", "for", "and", "or", "to",
  "का", "की", "के", "है", "हैं", "में",
  "को", "से", "और", "क्या", "कैसे"
]);

function tokenize(value) {
  return String(value || "")
    .toLocaleLowerCase()
    .match(/[\p{L}\p{N}]+/gu)
    ?.filter(word => word.length > 1 && !STOPWORDS.has(word)) || [];
}

function loadRecords() {
  try {
    const data = JSON.parse(
      fs.readFileSync(INDEX_PATH, "utf8")
    );

    return Array.isArray(data.records)
      ? data.records
      : [];
  } catch {
    return [];
  }
}

function retrieveKnowledge(question, limit = 3) {
  const queryTokens = new Set(tokenize(question));

  if (!queryTokens.size) return [];

  const records = loadRecords();

  const ranked = records.map(record => {
    const searchable = [
      record.question,
      ...(Array.isArray(record.keywords)
        ? record.keywords
        : []),
      record.answer
    ].join(" ");

    const documentTokens = new Set(tokenize(searchable));

    let matches = 0;

    for (const token of queryTokens) {
      if (documentTokens.has(token)) matches++;
    }

    const score = matches / queryTokens.size;

    return { record, score };
  });

  return ranked
    .filter(item => item.score >= 0.25)
    .sort((a, b) => b.score - a.score)
    .slice(0, Math.max(1, limit))
    .map(item => ({
      id: item.record.id,
      language: item.record.language,
      question: item.record.question,
      answer: item.record.answer,
      source: item.record.source || "",
      score: Number(item.score.toFixed(3))
    }));
}

module.exports = { retrieveKnowledge };
