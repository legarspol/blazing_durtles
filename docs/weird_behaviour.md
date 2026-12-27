# Weird behaviour

Oddities found while testing or migrating legacy code. They are kept as is until an issue decides otherwise. Rule 13 in `AGENTS.md` says when to add one.

## Answer grading

### 1. The fullwidth quotation mark becomes a question mark

- **Where:** `FuzzyMatching.cleanReplace()`, `case 0xFF02`.
- **Expected:** `＂` is replaced by `"`, like the other double quotes in the table.
- **Actual:** it is replaced by `?`.
- **Impact:** only answers typed with that character: it counts as a typo.
- **Test:** `FuzzyMatchingTest`, "a fullwidth quotation mark becomes a question mark".

### 2. A blank reference answer accepts up to two characters

- **Where:** `FuzzyMatching.getMatchScore()`, the `default` branch of the threshold `switch`.
- **Expected:** a blank reference answer matches nothing, or only a blank answer.
- **Actual:** length 0 has no case, so it gets the formula for long answers, `length / 7 + 2`. Any answer of one or two characters is accepted.
- **Impact:** none known. It needs a blank meaning from the API; the app refuses blank synonyms.
- **Test:** `FuzzyMatchingTest`, "an empty reference accepts up to two characters".

## Timeline

### 3. Reviews due later in the current hour are not counted

- **Where:** `TimeLine.addReview()`, `hasUpcomingReviews()` and `getNumUpcomingReviews()`.
- **Expected:** at 14:10, a review due at 14:40 counts as upcoming.
- **Actual:** it is not available yet, and upcoming only starts at the next hour, so it is in neither count.
- **Impact:** none as long as reviews are due on the hour, which is how the app schedules them.
- **Test:** `TimeLineTest`, "the first slot never counts as upcoming".

### 4. The next review date is not always the earliest

- **Where:** `TimeLine.getUpcomingReviewDate()`.
- **Expected:** the earliest date in the next hour that has reviews.
- **Actual:** the date of the review that was added first. With 15:30 added before 15:10, it returns 15:30. The query that supplies the reviews has no order.
- **Impact:** none as long as reviews are due on the hour.
- **Test:** `TimeLineTest`, "the next batch is the first upcoming slot with reviews".

## Session

### 5. Going back to the lesson presentation is not refused outside a lesson

- **Where:** `Session.goBackToPresentation()`.
- **Expected:** outside an active lesson quiz, it does nothing.
- **Actual:** it logs that this is not an active lesson session, but has no `return`, so it switches to the presentation anyway.
- **Impact:** none known. The menu only shows the action during a lesson quiz.
- **Test:** `SessionCharacterizationTest.goingBackToThePresentationIsNotRefusedInAReview`.

### 6. An undone question can go to the wrong place in the queue

- **Where:** `Session.putBack()`, used by undo and ignore.
- **Expected:** with an order such as "by level", an undone level 1 question goes back in front of the level 2 questions.
- **Actual:** the bucket comparison is the wrong way around, so it goes behind all later buckets.
- **Impact:** users with an advanced order who undo a question that had left the queue, meaning one they had answered correctly and moved on from.
- **Test:** `SessionSettingsCharacterizationTest.anUndoneQuestionOfAnEarlierBucketGoesToTheBackOfTheQueue`.

### 7. The kana vocabulary maximum does not limit kana vocabulary

- **Where:** `SubjectSelectionRules.notifySelected()` and `isWantedForStage()`.
- **Expected:** with a maximum of 1, a session prefers other items once it has one kana vocabulary item.
- **Actual:** selected kana vocabulary is never counted, and the limit is compared with the number of regular vocabulary items instead. The minimum has the same problem.
- **Impact:** users who set the "Kana Vocabulary" selection rule under the advanced settings.
- **Test:** `SessionSettingsCharacterizationTest.theKanaVocabularyMaximumDoesNotLimitKanaVocabulary`.

### 8. Kana vocabulary is prioritized as if it were a radical or kanji

- **Where:** `SessionPriority.CURRENT_LEVEL_RADICAL_KANJI_FIRST`.
- **Expected:** only radicals and kanji of the current level go first.
- **Actual:** the check is "not vocabulary", and `isVocabulary()` is false for kana vocabulary, so that goes first too.
- **Impact:** users who chose this priority under the advanced settings.
- **Test:** `SessionSettingsCharacterizationTest.kanaVocabularyCountsAsRadicalOrKanjiForTheCurrentLevelPriority`.

### 10. The shortcut for having no selection rules never runs

- **Where:** `SubjectSelectionRules.isEmpty()`, used by `Session.trimSelection()`.
- **Expected:** without any rule, `isEmpty()` is true and the first items are kept as they are.
- **Actual:** it compares with -1, but the constructor has already replaced every -1 with 0 or the largest integer. It is always false, so the rules are applied with no limits.
- **Impact:** none. The same items are kept.
- **Test:** `SessionSettingsCharacterizationTest.withoutAdvancedSettingsTheFirstItemsAreKeptAndSelectionRulesAreIgnored` covers the outcome.

### 11. The kana vocabulary minimum for lessons is never applied

- **Where:** `GlobalSettings.AdvancedLesson.getSubjectsKanaVocabularyMin()`.
- **Expected:** it reads the setting that the settings screen writes, `lesson_subjects_kana_vocabulary_min`.
- **Actual:** it reads `lesson_subjects_Kana_vocabulary_min`, with a capital K, which nothing writes. The minimum is always "not set".
- **Impact:** users who set a minimum for "Kana Vocabulary" in the advanced lesson settings.
- **Test:** none yet.

### 12. A lesson quiz can go back to the presentation after a restart

- **Where:** `Session.load()`, which uses `getNumStartedItems()`.
- **Expected:** a quiz with a finished item is restored as a quiz.
- **Actual:** only unfinished items count as started. If the app is killed when some items are finished and no other has an answer yet, the session is restored in the presentation. The finished items stay finished.
- **Impact:** users whose app is killed between two items of a lesson quiz: they have to start the quiz again.
- **Test:** `SessionLoadCharacterizationTest.aLessonQuizIsRestoredInThePresentationWhenNoUnfinishedItemIsStarted`.

## API

### 9. A malformed timestamp reads as "never happened"

- **Where:** `TextUtil.parseTimestampFromApi()`, used by `WaniKaniApiDateDeserializer`.
- **Expected:** a timestamp that cannot be parsed is an error, and the entity is not saved.
- **Actual:** `safe()` logs the exception and returns 0, the same value as a missing timestamp. An unreadable `burned_at` becomes "not burned".
- **Impact:** none known. It needs a malformed timestamp from the API.
- **Test:** none yet. The error path reaches `android.util.Log`, which is not mocked in JVM tests.
