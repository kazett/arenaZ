# Team + BR Team Mode

## Command
- `/teamup` (`/tu`, `/team`) — menu team
- `/teamup accept` / `deny` — undangan member
- `/teamup leave` — keluar (bukan ketua)
- `/teamup hud` — toggle HUD team

## Team (pure)
- Max 4 member
- Fitur: create, rename, warna, invite, kick, transfer ketua, disband
- **Tidak ada** rank / brangkas / permission rank
- Nametag: `[NAMA] player` warna team
- HUD: bossbar 1 baris `NAMA · online/total · KETUA` (flex semua resolusi)

## BR flow
1. `/panel` → Battle Royale → lobby host
2. **Mode:** One for All | Team Duo | Trio | Squad
3. **One for All:** Undang player biasa
4. **Team:**
   - Host Join (team) — host harus punya team, ketua pilih tepat N roster
   - Undang Team — ketua lawan pilih N member (boleh tanpa ketua)
5. Start — validasi roster lengkap
6. In-game Team mode: FF off, win = last team, disconnect = eliminasi + team lanjut

## File data
`plugins/ArenaZ/teams.yml`

## Config
```yaml
team:
  hud-enabled: true
  nametag-enabled: true
```


## Resource pack

Aset pack ada di **root repo** (png + json font). Build:

```bash
bash build-pack.sh
# → ArenaZ-Pack.zip + SHA1
```

CI upload ke release `latest-build`. Isi `config.yml`:

```yaml
resource-pack:
  url: "https://github.com/<user>/<repo>/releases/download/latest-build/ArenaZ-Pack.zip"
  sha1: "<dari release notes>"
  required: true
```

Player join → pack otomatis (sama seperti sebelum ada team).
