#!/bin/zsh
# Phase 0: after the plan limit resets, run garment tests with a lighter Codex setup and stop at the first limit error.
# usage: lean_batch.sh <wait-until HH:MM>
set -u
cd ${0:A:h}
until [[ $(date +%H:%M) > ${1:-00:00} ]]; do sleep 60; done
LEAN=(-m gpt-6-luna -c 'model_reasoning_effort="low"' --disable apps --disable browser_use --disable computer_use)
D=datasets/garments
run() {  # id garment-image coat-text extra-text [lean|full]
  local id=$1 img=$2 coat=$3 scene=$4 mode=${5:-full} root=runs/e0/$1
  mkdir -p $root; cp prompts/model-ref.png $img $root/
  cat > $root/prompt.txt <<P
Do not read any files or skills. Directly call your built-in image generation tool in EDIT mode on Image 1 (model-ref.png), using Image 2 (${img:t}) as the garment reference. Save the result in the current working directory as $id.png. Do not do anything else.

Image 1 = identity: preserve exactly the man's face, facial features, skin tone, hairstyle, and body proportions.
Image 2 = garment reference (ignore any person, other clothes or background in Image 2): replace his coat with the coat from Image 2, reproduced exactly: $coat
$scene Do NOT keep the original background or pose. Full body, vertical 2:3, centered. Leave clear empty ground below his shoes: the shoes must end at about 88% of the image height, never touching the bottom edge. Warm muted film grade. No text, logos, or watermark.

When finished, reply with one line: SAVED: <absolute path of $id.png>
P
  local args=(); [[ $mode == lean ]] && args=($LEAN)
  local start=$(date +%s)
  env -u OPENAI_API_KEY codex exec --skip-git-repo-check --ephemeral -s workspace-write $args -C $root --json \
    -o $root/last-message.txt "$(cat $root/prompt.txt)" -i $root/model-ref.png -i $root/${img:t} \
    < /dev/null > $root/events.jsonl 2> $root/stderr.txt
  local code=$? secs=$(( $(date +%s) - start ))
  local usage=$(grep -o '"usage":{[^}]*}' $root/events.jsonl | tail -1)
  local ok=no; [[ -f $root/$id.png ]] && ok=yes
  echo "$(date +%H:%M) $id mode=$mode exit=$code seconds=$secs image=$ok $usage" | tee -a runs/e0/lean_batch.log
  grep -q 'usage limit' $root/events.jsonl && { echo "LIMIT: $(grep -o 'try again at [^.\"]*' $root/events.jsonl | head -1)" | tee -a runs/e0/lean_batch.log; exit 3; }
  [[ $ok == yes ]]
}
G1='long relaxed-fit dark chocolate brown suede coat ending below the knee; small shirt-style point collar (NOT lapels); raglan sleeves with diagonal seams from neck to underarm; single-breasted with one row of grey-blue buttons; two slanted welt pockets at hip height; horizontal panel seams at the waist and at the knee; tonal topstitching; mottled brushed suede nap.'
G2='regular-fit light brown and beige wool HERRINGBONE coat (keep the herringbone weave pattern clearly visible), notched lapels, single-breasted with three black buttons, two slanted welt pockets at hip height, below-knee length.'
G4='charcoal grey water-repellent cotton balmacaan coat, small point collar (no lapels, no epaulettes, no belt), raglan sleeves with adjustable button tabs at the cuffs, single-breasted with four black buttons, two slanted piped pockets at hip height, knee length.'
# 1) lean setup check; if the light model cannot make images, fall back to the default setup once
run g1b $D/G1/worn-noface.jpg "$G1" 'Wear it buttoned, with a white oxford shirt, light grey wool trousers and dark brown suede chelsea boots. New location: a minimalist concrete gallery interior with a large window, cool daylight. He walks toward the camera mid-stride.' \
  || run g1b-full $D/G1/worn-noface.jpg "$G1" 'Wear it buttoned, with a white oxford shirt, light grey wool trousers and dark brown suede chelsea boots. New location: a minimalist concrete gallery interior with a large window, cool daylight. He walks toward the camera mid-stride.' full || exit 1
M=lean; [[ -f runs/e0/g1b/g1b.png ]] || M=full
run g2a $D/G2/product.jpg "$G2" 'Wear it open over a cream cable-knit crewneck sweater (round neck), ecru straight jeans and dark brown suede loafers. New location: a bookshop corner with wooden shelves, warm lamp light. He stands, one hand in a coat pocket.' $M
run g4a $D/G4/product.jpg "$G4" 'Wear it buttoned with a burgundy knit polo, mid-blue straight jeans and white leather sneakers. New location: a rainy city crosswalk at dusk with wet reflections. He stands holding a black umbrella at his side, closed.' $M
run g1c $D/G1/product.jpg "$G1" 'Wear it open over a black turtleneck, black wide trousers and black leather loafers. New location: a sunlit white seaside terrace with a low stone wall. He leans lightly on the wall.' $M
run g2b $D/G2/worn.jpg "$G2" 'Wear it buttoned with a light blue oxford shirt, navy wool trousers and brown leather derbies. New location: an autumn park path with fallen leaves, soft afternoon light. He walks past the camera.' $M
run g4b $D/G4/worn.jpg "$G4" 'Wear it open over a grey hoodie, black trousers and black boots. New location: an empty underground parking garage with cool fluorescent light. He stands facing the camera.' $M
echo "$(date +%H:%M) batch done" | tee -a runs/e0/lean_batch.log
