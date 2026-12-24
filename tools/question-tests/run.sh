#!/bin/sh
# Asks the Sage every question in the bank and checks his answers. No game or RuneLite needed.
#   sh tools/question-tests/run.sh             the whole bank, then every skill (free and members)
#   sh tools/question-tests/run.sh "a question"  just show the answer
set -e
cd "$(dirname "$0")/../.."
B=build/question-tests
rm -rf $B/src $B/classes; mkdir -p $B/src/com/sagemode $B/classes
S=src/main/java/com/sagemode
for c in SageChat SageGuides SageKnowledge Say LanguageModel SageMeaning SageExpert SagePhrasing SageSkills SageBanter SageEveryday; do cp $S/$c.java $B/src/com/sagemode/; done
cp tools/question-tests/QuestionTest.java $B/src/com/sagemode/
javac -encoding UTF-8 -d $B/classes $B/src/com/sagemode/*.java
ask() { java $1 -Dfresh=1 -cp $B/classes com.sagemode.QuestionTest "@$2"; }
if [ $# -gt 0 ]; then
	for q in "$@"; do echo "$q"; done > $B/one.txt
	ask -Dmem=${MEMBERS:-false} $B/one.txt
	exit
fi
python3 tools/question-tests/questions.py
ask -Dmem=false $B/questions.txt > $B/answers.txt
python3 tools/question-tests/check.py questions 200
python3 tools/question-tests/skill_questions.py
for m in false true; do
	ask -Dmem=$m $B/skill_questions.txt > $B/answers.txt
	python3 tools/question-tests/check.py skill_questions 200
done
