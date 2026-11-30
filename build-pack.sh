#!/usr/bin/env bash
# Rakit resource pack dari aset flat di root repo (sama kayak workflow GitHub).
# Output: ArenaZ-Pack.zip + SHA1 di stdout (buat config resource-pack.sha1).
set -euo pipefail
OUT=ArenaZ-Pack.zip
rm -rf pack-build "$OUT"

FONT=pack-build/assets/zetminigames/textures/font
SPR=pack-build/assets/minecraft/textures/gui/sprites
mkdir -p pack-build/assets/zetminigames/font "$FONT" "$SPR/boss_bar" "$SPR/widget"

cp pack.mcmeta pack-build/pack.mcmeta
cp hud.json hud_low.json hud_top.json hud_bottom.json hud_team.json hud_side.json panel.json \
   gui.json gui_b.json gui_v1.json gui_v3.json pack-build/assets/zetminigames/font/

for f in hud_panel hud_frame hud_skull hud_item hud_alive hud_logo hud_border \
         hud_banner hud_banner_round hud_banner_draw hud_winframe hud_icons hud_bar \
         hud_count hud_tpwarn hud_banner_go hud_banner_swap hud_banner_elim hud_banner_ready \
         hud_br hud_arrows hud_bottom hud_lava hud_panel_br \
         hud_team_l hud_team_m hud_team_r hud_team_icon \
         gui_layers gui_layers_b gui_text; do
  cp "${f}.png" "$FONT/${f}.png"
done
cp panel_banner_pof.png panel_banner_ds.png panel_banner_mace.png panel_banner_br.png \
   panel_step1.png panel_step2.png panel_step3.png "$FONT/"

# Bossbar WHITE transparan biar HUD font keliatan bersih
cp bar_clear.png "$SPR/boss_bar/white_background.png"
cp bar_clear.png "$SPR/boss_bar/white_progress.png"

# Widget dialog /panel
cp ui_button.png     "$SPR/widget/button.png"
cp ui_button_hl.png  "$SPR/widget/button_highlighted.png"
cp ui_button_off.png "$SPR/widget/button_disabled.png"
cp ui_field.png      "$SPR/widget/text_field.png"
cp ui_field_hl.png   "$SPR/widget/text_field_highlighted.png"
cp ui_check.png        "$SPR/widget/checkbox.png"
cp ui_check_hl.png     "$SPR/widget/checkbox_highlighted.png"
cp ui_check_on.png     "$SPR/widget/checkbox_selected.png"
cp ui_check_on_hl.png  "$SPR/widget/checkbox_selected_highlighted.png"
NINE='{"gui":{"scaling":{"type":"nine_slice","width":200,"height":20,"border":3}}}'
for n in button button_highlighted button_disabled; do echo "$NINE" > "$SPR/widget/$n.png.mcmeta"; done
FLD='{"gui":{"scaling":{"type":"nine_slice","width":200,"height":20,"border":2}}}'
for n in text_field text_field_highlighted; do echo "$FLD" > "$SPR/widget/$n.png.mcmeta"; done

(cd pack-build && zip -qr "../$OUT" .)
echo "=== Resource pack siap ==="
sha1sum "$OUT"
echo "Isi SHA1 ke config.yml → resource-pack.sha1"
echo "URL (setelah release GitHub):"
echo "  https://github.com/<user>/<repo>/releases/download/latest-build/ArenaZ-Pack.zip"
