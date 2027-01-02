#!/usr/bin/env bash
# Fast offline checks before attempting an Android build. Requires JDK and Python 3.
set -euo pipefail
cd "$(dirname "$0")/.."
classes="$(mktemp -d)"
trap 'rm -rf "$classes"' EXIT
javac -encoding UTF-8 -d "$classes" app/src/main/java/com/shivai/memory/{SpeakerMath,NoteEngine,NameDetector,ConversationIdentity,TranscriptPolicy,LiveDraft,ProfileTransfer,EnrollmentQuality,SpeechAccuracy,CriticalFacts,LiveWorkQueue,VoiceConsistency,VerifiedModelPack,NameEvidence,SpeakerReview,ShareText,MeetingMerge,MeetingTransfer,AudioVault,BackupFile,KnownNames,AmountText,SoundKey,EnglishWords,MixedText,NameMatch,PauseCutter,MeetingCode,Roman,EventPlan,Seating,RoleCheck,DeadAir,MemoryTier}.java tests/*.java
for file in tests/*Test.java; do
  name="$(basename "$file" .java)"
  java -cp "$classes" "com.shivai.memory.$name" app/src/main/assets/notes-model.tsv
done
python3 tools/test_ui_gate.py
python3 tools/test_apk_packages.py
python3 tools/security_scan.py
# Recheck archived speaker measurements with the current logic.
# This is a replay, NOT a new native inference or Android build.
failed=0
java -cp "$classes" com.shivai.memory.SpeakerEmbeddingReport validation/host-speakers-099.tsv || failed=1
java -cp "$classes" com.shivai.memory.SpeakerEmbeddingReport validation/host-speakers-099-held-out.tsv || failed=1
java -cp "$classes" com.shivai.memory.EnrollmentReplayReport validation/host-enrollment-0910.tsv validation/host-speakers-099-held-out.tsv || failed=1
exit "$failed"
