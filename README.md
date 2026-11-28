# ArenaZ

Minigame (POF, Deathswap, Mace, Battle Royale) + sistem **Team** pure.

## Build

```bash
# Jar (Java 21)
mvn -B package

# Resource pack (output: ArenaZ-Pack.zip + SHA1)
bash build-pack.sh
```

GitHub Actions (push): build jar + pack → release tag **`latest-build`**.

## Resource pack (otomatis ke player)

1. Push ke GitHub → tunggu Actions selesai
2. Buka **Releases → Latest build**
3. Copy URL pack + SHA1 ke `plugins/ArenaZ/config.yml`:

```yaml
resource-pack:
  url: "https://github.com/<user>/<repo>/releases/download/latest-build/ArenaZ-Pack.zip"
  sha1: "<sha1 dari release notes>"
  required: true
  prompt: "Resource pack ArenaZ"
```

4. Restart / reload config. Player join → pack terkirim otomatis (`PackListener`).

Kalau `url` kosong, HUD custom mati (fallback actionbar).

## Commands

| Command | Fungsi |
|---------|--------|
| `/panel` | Panel minigame / lobby BR |
| `/teamup` (`/tu`, `/team`) | Menu team |
| `/pof ready\|leave\|cancel` | Internal lobby |

Detail team + BR team mode: lihat [TEAM.md](TEAM.md).

## Target

- Paper **1.21.11**
- Java **21**
