# Team + BR Team Mode

## Command
- `/teamup` (`/tu`, `/team`) — menu team
- `/teamup accept` / `deny` — undangan member
- `/teamup leave` — keluar (bukan ketua)
- `/teamup hud` — toggle HUD team

## Team (pure)
- Member bebas (gak ada batas); yang main BR dipilih lewat /roster (Duo 2 / Trio 3 / Squad 4)
- Fitur: create, rename, warna, invite, kick, transfer ketua, disband
- **Tidak ada** rank / brangkas / permission rank
- Nametag: `[NAMA] player` warna team
- HUD lobby: sidebar kanan-tengah `[LOGO] NAMATEAM` + `[LOGO] P1 nama` … + `ONLINE x/y` (ikut GUI scale, rapi di semua resolusi)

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


## HUD Battle Royale
- Tengah atas (bossbar, ramping): fase zona + jam match, status PVP, bar waktu zona
- Kanan-tengah (sidebar): `HIDUP x/y` + roster team `[LOGO] P1 nama 2K` (mati = abu-abu dicoret); One for All = `KILL n`
- Bawah (actionbar): panah + jarak ke zona + kill
- Mati total sidebar: `hud.sidebar-enabled: false`

## History match
Satu match = satu file di `plugins/ArenaZ/history/`:
- `br/br_2026-11-30_14-05-33.yml`
- `pof/pof_...yml`, `ds/ds_...yml` (Deathswap), `mace/mace_...yml`
`history.yml` lama otomatis dipecah ke `history/br/` (backup `history.yml.bak`).

## Loot BR
Enchant item maks 4, armor maks 3 (chance & rarity sama kayak senjata).
