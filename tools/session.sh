#!/bin/bash
# Runs on a Linux runner: builds every new commit of main as tools/steps.sh says for this LANE, keeps what is already
# built, and pushes what came out to the branch "results-<lane>". Ends ten minutes after the last commit.
idle=0; last=""
while [ $idle -lt 60 ]; do
  git fetch -q --depth 1 origin main
  head=$(git rev-parse FETCH_HEAD)
  if [ "$head" = "$last" ]; then idle=$((idle + 1)); sleep 10; continue; fi
  last=$head; idle=0
  git reset -q --hard "$head"
  rm -rf /tmp/out; mkdir -p /tmp/out
  cp tools/steps.sh tools/send.sh /tmp/
  export HEAD_SHA="$head"
  start=$(date +%s)
  bash /tmp/steps.sh /tmp/out > /tmp/out/steps.log 2>&1
  echo "exit $? in $(($(date +%s) - start)) s" >> /tmp/out/steps.log
  tail -5 /tmp/out/steps.log
  sh /tmp/send.sh done
done
