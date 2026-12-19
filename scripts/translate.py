#!/usr/bin/env python3
"""محرك ترجمة واحد لكل المحتوى الأجنبي في ريال TV (Saqoula-TV).

صاحب المشروع طلب: «أي أخبار من مواقع إنجليزية تترجم، وعايز محرك ترجمة لكل حاجة
— أخبار/ألعاب/أي داتا». الملف ده هو الطبقة الواحدة اللي كل حاجة بتستدعيها.

قواعد ثابتة (مش قابلة للتفاوض):
  1. النص الأصلي مابيتلمسش أبدًا — الترجمة بتتكتب في حقل `_ar` لوحده.
  2. العربي الرسمي قبل الآلي: أسماء الفرق والبطولات والقنوات والملاعب واللاعبين
     بتتاخد من scripts/team_names.py و scripts/player_names.py و
     scripts/venue_names.py و docs/data/player_names_ar.json. الآلي للحاجة اللي
     مش فيهم بس.
  3. أسماء اللاعبين ممنوع تترجم آليًا: الاسم المش موجود = null (قرار المشروع).
  4. حقل `_ar` بيتكتب فيه لو كان فاضي أو نسخة حرفية من الإنجليزي. لو فيه قيمة
     مختلفة فعلاً بيتساب زي ما هو — مفيش دهس خالص.
  5. الكشف من النص نفسه: نسبة الحروف العربية أقل من 20% = أجنبي.

المصادر المجانية (بلا مفتاح، وكل واحد بيفشل بهدوء):
  google  : translate.googleapis.com/translate_a/single?client=gtx  (الأساسي)
  mymemory: api.mymemory.translated.net/get                          (احتياطي)
  libre   : libretranslate.com/translate                             (احتياطي تاني)

التشغيل:
  python scripts/translate.py                     # كل الملفات + التقرير
  python scripts/translate.py --only news,previews
  python scripts/translate.py --dry-run --verbose  # قراءة بس، مفيش طلبات ولا كتابة
"""

from __future__ import annotations

import argparse
import datetime as dt
import hashlib
import json
import os
import pathlib
import re
import sys
import time
import unicodedata
import urllib.parse
import urllib.request

ROOT = pathlib.Path(__file__).resolve().parents[1]
sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
from sport_filter import (  # noqa: E402
    fingerprint as news_fingerprint,
    is_sports,
    primary_team,
)
DATA_DIR = ROOT / "docs" / "data"
SCRIPTS_DIR = ROOT / "scripts"
CACHE_PATH = DATA_DIR / ".translate_cache.json"
REPORT_PATH = DATA_DIR / "translation_report.json"
CAIRO = dt.timezone(dt.timedelta(hours=2))

# ---------------------------------------------------------------- ثوابت النص

ARABIC_RE = re.compile(r"[\u0600-\u06FF\u0750-\u077F\u08A0-\u08FF\uFB50-\uFDFF\uFE70-\uFEFF]")
LATIN_RE = re.compile(r"[A-Za-z]")
LETTER_RE = re.compile(r"[A-Za-z\u0600-\u06FF]")
INVISIBLE_RE = re.compile(r"[\u200b-\u200f\u202a-\u202e\u2066-\u2069\ufeff]")
SPACES_RE = re.compile(r"\s+")
URLISH_RE = re.compile(r"(https?://|www\.|@|\.(?:com|net|org|dev|io|me|ly)\b)", re.I)
TECH_RE = re.compile(r"^(?:DVB|MPEG|HEVC|AVC|H\.?26\d|HD|UHD|4K|SD|FEC|IP)\b", re.I)
FORM_RE = re.compile(r"^[WDL]{2,6}$")

# قيم شرطية أو علامات (مش نص للعرض) — ممنوع تتترجم
MARKER_VALUES = {
    "home", "away", "draw", "neutral", "tv", "app", "unknown", "scheduled",
    "live", "finished", "encrypted", "clear", "discovered", "win", "lose",
    "lost", "won", "yes", "no", "true", "false", "none", "null", "mixed",
    "men", "women", "male", "female", "first", "second", "both", "auto",
    "primary", "secondary", "verified", "n/a", "na", "hd", "sd", "uhd",
}

MIN_CHARS = 2
ARABIC_MIN_RATIO = 0.20

GOOGLE_URL = "https://translate.googleapis.com/translate_a/single"
MYMEMORY_URL = "https://api.mymemory.translated.net/get"
LIBRE_URL = "https://libretranslate.com/translate"
MAX_CHUNK = 2000
MYMEMORY_CHUNK = 450
USER_AGENT = "Mozilla/5.0 (compatible; SaqoulaTV/1.0; +https://github.com/Abu3obida10/Saqoula-TV)"

NEWS_FILES = ("news.json", "news_telegram.json")

NEWS_FIELDS = (
    ("title", "title_ar"),
    ("summary", "summary_ar"),
    ("full_text", "body_ar"),
    ("body", "body_ar"),
    ("text", "body_ar"),
    ("caption", "body_ar"),
)

# نوع الحقل: بيفرق في ترتيب المصادر (عربي رسمي قبل آلي)
FIELD_KIND = {
    "home": "team", "away": "team", "home_team": "team", "away_team": "team",
    "winner": "team", "team": "team",
    "competition": "competition", "league": "competition", "tournament": "competition",
    "venue": "venue", "stadium": "venue", "arena": "venue",
    "referee": "person", "commentator": "person",
    "player": "player", "assist": "player", "scorer": "player",
    "channel": "channel", "platform": "channel", "name": "name",
    "title": "text", "summary": "text", "full_text": "text", "body": "text",
    "text": "text", "caption": "text", "description": "text",
    "city": "place", "country": "place",
}

AR_FIELDS = {
    "venue_ar", "stadium_ar", "referee_ar", "commentator_ar", "competition_ar",
    "league_ar", "channel_ar", "platform_ar", "name_ar", "city_ar", "country_ar",
    "title_ar", "summary_ar", "body_ar", "description_ar", "team_ar", "home_ar",
    "away_ar",
}

SKIP_FIELDS = {
    "source", "sources", "link", "url", "image", "logo", "hash", "id", "game_id",
    "channel_id", "match_id", "comp_id", "competition_id", "updated_at",
    "published_at", "fetched_at", "kickoff", "channels_updated_at", "status", "kind",
    "form", "formation", "sat", "tp", "satellite", "position", "service_name",
    "transponder_id", "standard", "encryption", "proof", "tier", "favourite", "basis",
    "label_ar", "note_ar", "lineup_source", "channel_en", "name_en", "home_score",
    "away_score", "attendance", "round", "lineups_365", "lineups_worker", "livefeed",
    "prediction", "table", "absences", "head_to_head", "importance", "slug", "key",
    "type", "lang", "category", "teams", "minute", "player_id", "team_id",
    "stream_url", "logo_url", "image_url", "poster", "thumb", "time", "date",
}


# ---------------------------------------------------------------- أدوات نص

def clean_text(value: object) -> str:
    if not isinstance(value, str):
        return ""
    text = unicodedata.normalize("NFC", INVISIBLE_RE.sub("", value))
    return SPACES_RE.sub(" ", text).strip()


def arabic_ratio(text: str) -> float:
    letters = LETTER_RE.findall(text or "")
    if not letters:
        return 0.0
    return len(ARABIC_RE.findall("".join(letters))) / len(letters)


def is_arabic(text: str) -> bool:
    return arabic_ratio(text) >= ARABIC_MIN_RATIO


def is_foreign(text: str) -> bool:
    clean = clean_text(text)
    if len(clean) < MIN_CHARS or not LATIN_RE.search(clean):
        return False
    return arabic_ratio(clean) < ARABIC_MIN_RATIO


def looks_translatable(text: str) -> bool:
    """أجنبي فعلًا + نص عرض، مش رابط ولا تردد ولا كود ولا قيمة شرطية."""
    clean = clean_text(text)
    if not is_foreign(clean):
        return False
    if clean.lower() in MARKER_VALUES:
        return False
    if URLISH_RE.search(clean) or TECH_RE.match(clean) or FORM_RE.match(clean):
        return False
    if not re.search(r"[A-Za-z]{3,}", clean):
        return False
    if re.fullmatch(r"[A-Z0-9 .,:/%+\-()']+", clean) and len(clean) <= 6:
        return False
    return True


NEWS_LINK_RE = re.compile(r"(https?://\S+|www\.\S+|(?<!\w)@[A-Za-z0-9_]+|\b[A-Za-z0-9-]+\.(?:com|net|org|dev|io|me|ly|co|tv|info|app)\b)")


def split_news_links(text: str) -> tuple[str, list[str]]:
    """يفصل اللينكات والمنشن عن نص الخبر قبل الترجمة ويرجّعهم زي ما هم."""
    links = NEWS_LINK_RE.findall(text or "")
    if not links:
        return text, []
    body = re.sub(r"\s+", " ", NEWS_LINK_RE.sub(" ", text or "")).strip()
    return body, links


def chunk_text(text: str, limit: int) -> list[str]:
    """تقسيم النص لدفعات في حدود limit من غير ما نقطع كلمة في النص العادي."""
    text = text.strip()
    if not text:
        return []
    if len(text) <= limit:
        return [text]
    chunks: list[str] = []
    for block in re.split(r"(?<=\n)", text):
        while len(block) > limit:
            cut = block.rfind(" ", 0, limit)
            cut = cut if cut > int(limit * 0.6) else limit
            chunks.append(block[:cut].strip())
            block = block[cut:]
        if block.strip():
            chunks.append(block.strip())
    merged: list[str] = []
    for chunk in chunks:
        if merged and len(merged[-1]) + len(chunk) + 1 <= limit:
            merged[-1] = merged[-1] + " " + chunk
        else:
            merged.append(chunk)
    return [chunk for chunk in merged if chunk]


def detect_lang(text: str) -> str:
    clean = clean_text(text)
    if not clean:
        return "unknown"
    if is_arabic(clean):
        return "ar"
    lowered = clean.lower()
    if re.search(r"[\u00e1\u00e9\u00ed\u00f3\u00fa\u00f1\u00bf\u00a1]|\b(?:el|la|los|las|del|que|con|para|por)\b", lowered):
        return "es"
    if re.search(r"[\u00e0\u00e8\u00ec\u00f2\u00f9\u00e7]|\b(?:le|les|des|du|et|sur|pour|avec)\b", lowered):
        return "fr"
    if LATIN_RE.search(clean):
        return "en"
    return "unknown"


# ---------------------------------------------------------------- العربي الرسمي

class OfficialNames:
    """الأسماء العربية الرسمية من سكربتات المشروع + ملف الوركر (7734 اسم)."""

    def __init__(self, scripts_dir: pathlib.Path, data_dir: pathlib.Path) -> None:
        self.scripts_dir = pathlib.Path(scripts_dir)
        self.modules: dict[str, object] = {}
        if str(self.scripts_dir) not in sys.path:
            sys.path.insert(0, str(self.scripts_dir))
        for module_name in ("team_names", "player_names", "venue_names"):
            try:
                self.modules[module_name] = __import__(module_name)
            except Exception as error:  # noqa: BLE001
                print(f"{module_name} مش متاح ({type(error).__name__}) — بنكمّل من غيره")
        self.team = self._fn("team_names", "team_name_ar")
        self.competition = self._fn("team_names", "competition_name_ar")
        self.channel = self._fn("player_names", "channel_name_ar")
        self.player = self._fn("player_names", "player_name_ar")
        self.venue = self._fn("venue_names", "venue_name_ar", "venue_ar", "stadium_name_ar")
        self.player_map = self._load_player_map(data_dir)

    def _fn(self, module_name: str, *names: str):
        module = self.modules.get(module_name)
        if module is None:
            return None
        for name in names:
            fn = getattr(module, name, None)
            if callable(fn):
                return fn
        return None

    def _load_player_map(self, data_dir: pathlib.Path) -> dict[str, str]:
        path = data_dir / "player_names_ar.json"
        mapping: dict[str, str] = {}
        if not path.exists():
            return mapping
        try:
            raw = json.loads(path.read_text(encoding="utf-8"))
        except Exception:  # noqa: BLE001
            return mapping

        def add(en: object, ar: object) -> None:
            if isinstance(en, str) and isinstance(ar, str) and en.strip() and ar.strip():
                mapping[en.strip().lower()] = ar.strip()

        if isinstance(raw, dict):
            plain = False
            for key, value in raw.items():
                if isinstance(value, str):
                    add(key, value)
                    plain = True
                elif isinstance(value, list):
                    for entry in value:
                        if isinstance(entry, dict):
                            add(entry.get("name") or entry.get("en") or entry.get("player"),
                                entry.get("ar") or entry.get("name_ar") or entry.get("player_ar"))
                elif isinstance(value, dict):
                    add(value.get("en") or value.get("name"),
                        value.get("ar") or value.get("name_ar"))
            if not plain and not mapping:
                for entry in raw.get("names") or []:
                    if isinstance(entry, dict):
                        add(entry.get("en") or entry.get("name"), entry.get("ar") or entry.get("name_ar"))
        elif isinstance(raw, list):
            for entry in raw:
                if isinstance(entry, dict):
                    add(entry.get("en") or entry.get("name") or entry.get("player"),
                        entry.get("ar") or entry.get("name_ar") or entry.get("player_ar"))
        return mapping

    def lookup(self, kind: str, text: str) -> str | None:
        clean = clean_text(text)
        if not clean:
            return None
        if is_arabic(clean):
            return clean
        try:
            if kind == "team" and self.team:
                return self.team(clean)
            if kind == "competition" and self.competition:
                return self.competition(None, clean)
            if kind in ("channel", "name") and self.channel:
                return self.channel(clean)
            if kind == "player":
                found = self.player(clean) if self.player else None
                return found or self.player_map.get(clean.lower())
            if kind == "venue" and self.venue:
                return self.venue(clean)
        except Exception:  # noqa: BLE001
            return None
        return None


# ---------------------------------------------------------------- المحرك

class Engine:
    """جوجل ثم MyMemory ثم LibreTranslate، مع كاش وحد طلبات وعمل idempotent."""

    def __init__(
        self,
        cache_path: pathlib.Path = CACHE_PATH,
        delay: float = 0.3,
        max_retries: int = 3,
        timeout: int = 20,
        max_requests: int = 1500,
        dry_run: bool = False,
        verbose: bool = False,
    ) -> None:
        self.cache_path = cache_path
        self.delay = delay
        self.max_retries = max_retries
        self.timeout = timeout
        self.max_requests = max_requests
        self.dry_run = dry_run
        self.verbose = verbose
        self.offline = os.environ.get("SAQOULA_TRANSLATE_OFFLINE") == "1"
        self.cache: dict[str, dict] = {}
        self.dirty = False
        self.requests = 0
        self.stats = {
            "texts": 0,
            "translated": 0,
            "from_cache": 0,
            "official": 0,
            "skipped_arabic": 0,
            "failed": 0,
            "budget_stop": 0,
            "providers": {"google": 0, "mymemory": 0, "libretranslate": 0},
        }
        self.failures: list[dict] = []
        self.last_error = ""
        self._load_cache()

    def _load_cache(self) -> None:
        if not self.cache_path.exists():
            return
        try:
            raw = json.loads(self.cache_path.read_text(encoding="utf-8"))
            if isinstance(raw, dict):
                self.cache = {key: value for key, value in raw.items() if isinstance(value, dict)}
        except Exception as error:  # noqa: BLE001
            print(f"كاش مش مقروء ({error}) — بنبدأ من الأول")

    def save_cache(self) -> None:
        if self.dry_run or not self.dirty:
            return
        try:
            self.cache_path.parent.mkdir(parents=True, exist_ok=True)
            self.cache_path.write_text(
                json.dumps(self.cache, ensure_ascii=False, sort_keys=True), encoding="utf-8"
            )
            self.dirty = False
        except Exception as error:  # noqa: BLE001
            print(f"تعذر حفظ الكاش: {error}")

    @staticmethod
    def _key(text: str) -> str:
        return hashlib.sha1(clean_text(text).encode("utf-8")).hexdigest()

    def _http(self, url: str, payload: dict | None = None) -> str:
        data = None
        headers = {"User-Agent": USER_AGENT, "Accept": "application/json"}
        if payload is not None:
            data = json.dumps(payload).encode("utf-8")
            headers["Content-Type"] = "application/json"
        request = urllib.request.Request(url, data=data, headers=headers)
        with urllib.request.urlopen(request, timeout=self.timeout) as response:
            return response.read().decode("utf-8", "replace")

    def _call_google(self, text: str) -> tuple[str, str]:
        parts: list[str] = []
        lang = ""
        for chunk in chunk_text(text, MAX_CHUNK):
            query = urllib.parse.urlencode(
                {"client": "gtx", "sl": "auto", "tl": "ar", "dt": "t", "q": chunk}
            )
            raw = self._http(f"{GOOGLE_URL}?{query}")
            self.requests += 1
            parsed = json.loads(raw)
            segments = parsed[0] if isinstance(parsed, list) and parsed else []
            translated = "".join(
                str(segment[0]) for segment in segments
                if isinstance(segment, list) and segment and segment[0]
            )
            if not translated.strip():
                raise ValueError("رد جوجل فاضي")
            parts.append(translated.strip())
            if isinstance(parsed, list) and len(parsed) > 2 and isinstance(parsed[2], str):
                lang = parsed[2]
        return ("\n" if "\n" in text else " ").join(parts), lang

    def _call_mymemory(self, text: str) -> tuple[str, str]:
        parts: list[str] = []
        for chunk in chunk_text(text, MYMEMORY_CHUNK):
            query = urllib.parse.urlencode({"q": chunk, "langpair": "en|ar"})
            raw = self._http(f"{MYMEMORY_URL}?{query}")
            self.requests += 1
            parsed = json.loads(raw)
            data = (parsed or {}).get("responseData") or {}
            translated = data.get("translatedText") or ""
            if not translated or "MYMEMORY WARNING" in translated.upper():
                raise ValueError("رد MyMemory فاضي")
            parts.append(translated.strip())
        return ("\n" if "\n" in text else " ").join(parts), ""

    def _call_libre(self, text: str) -> tuple[str, str]:
        raw = self._http(LIBRE_URL, {"q": text, "source": "auto", "target": "ar", "format": "text"})
        self.requests += 1
        parsed = json.loads(raw)
        translated = (parsed or {}).get("translatedText") or ""
        if not translated.strip():
            raise ValueError("رد LibreTranslate فاضي")
        detected = parsed.get("detectedLanguage") or {}
        return translated.strip(), str(detected.get("language", ""))

    def translate(self, text: str) -> dict | None:
        clean = clean_text(text)
        if not clean:
            return None
        self.stats["texts"] += 1
        key = self._key(clean)
        cached = self.cache.get(key)
        if cached and cached.get("ar"):
            self.stats["from_cache"] += 1
            return {
                "ar": cached["ar"],
                "src": cached.get("src", "cache"),
                "lang": cached.get("lang", ""),
                "cached": True,
            }
        if self.dry_run:
            return None
        if self.requests >= self.max_requests:
            self.stats["budget_stop"] += 1
            return None
        if self.offline:  # للتجربة المحلية بس — مش بيشتغل على Actions
            self.cache[key] = {"ar": f"[offline] {clean[:60]}", "src": "offline", "lang": "en"}
            self.dirty = True
            self.stats["translated"] += 1
            return {"ar": self.cache[key]["ar"], "src": "offline", "lang": "en", "cached": False}

        for provider, caller in (
            ("google", self._call_google),
            ("mymemory", self._call_mymemory),
            ("libretranslate", self._call_libre),
        ):
            for attempt in range(1, self.max_retries + 1):
                try:
                    arabic, lang = caller(clean)
                except Exception as error:  # noqa: BLE001
                    self.last_error = f"{provider}: {type(error).__name__}: {error}"
                    if self.verbose:
                        print(f"  {provider} محاولة {attempt}: {self.last_error}")
                    if attempt < self.max_retries:
                        time.sleep(min(2 ** (attempt - 1), 6))
                    continue
                time.sleep(self.delay)
                arabic = clean_text(arabic)
                if not arabic or not ARABIC_RE.search(arabic):
                    self.last_error = f"{provider}: ترجمة من غير حروف عربية"
                    continue
                self.cache[key] = {"ar": arabic, "src": provider, "lang": lang}
                self.dirty = True
                self.stats["translated"] += 1
                self.stats["providers"][provider] += 1
                if len(self.cache) % 60 == 0:
                    self.save_cache()
                return {"ar": arabic, "src": provider, "lang": lang, "cached": False}

        self.stats["failed"] += 1
        if len(self.failures) < 25:
            self.failures.append({"text": clean[:160], "error": self.last_error or "فشل من غير رسالة"})
        return None


# ---------------------------------------------------------------- الملفات

def read_json(path: pathlib.Path) -> object | None:
    if not path.exists():
        return None
    try:
        return json.loads(path.read_text(encoding="utf-8"))
    except Exception as error:  # noqa: BLE001
        print(f"{path.name}: مش JSON سليم ({error}) — تخطي")
        return None


def write_json(path: pathlib.Path, payload: object) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(payload, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")


class Runner:
    def __init__(self, engine: Engine, names: OfficialNames, verbose: bool = False) -> None:
        self.engine = engine
        self.names = names
        self.verbose = verbose
        self.files: dict[str, dict] = {}
        self.ar_fixed: list[dict] = []
        self.ar_fixed_count = 0
        self.ar_kept: list[dict] = []
        self.ar_left = 0
        self.player_null: set[str] = set()

    def _file_stats(self, filename: str) -> dict:
        return self.files.setdefault(
            filename,
            {
                "translated": 0, "from_cache": 0, "official": 0, "failed": 0,
                "skipped_arabic": 0, "ar_fields_fixed": 0, "ar_fields_left": 0,
                "fields": {},
            },
        )

    def _translate_field(self, filename: str, kind: str, text: str) -> tuple[str | None, str]:
        stats = self._file_stats(filename)
        official = self.names.lookup(kind, text)
        if official:
            stats["official"] += 1
            self.engine.stats["official"] += 1
            return official, "official"
        if kind == "player":
            # قرار المشروع: أسماء اللاعبين ممنوع تتترجم آليًا — null وخلاص
            self.player_null.add(clean_text(text))
            return None, "player_skipped"
        result = self.engine.translate(text)
        if not result:
            stats["failed"] += 1
            return None, "failed"
        if result["cached"]:
            stats["from_cache"] += 1
        else:
            stats["translated"] += 1
        return result["ar"], result["src"]

    def _note_field(self, filename: str, field: str) -> None:
        stats = self._file_stats(filename)
        stats["fields"][field] = stats["fields"].get(field, 0) + 1

    # -------------------------------------------------------------- الأخبار

    def pass_news(self, filename: str) -> None:
        path = DATA_DIR / filename
        payload = read_json(path)
        if payload is None:
            self._file_stats(filename)["missing"] = 1
            return
        items = payload.get("items") if isinstance(payload, dict) else payload
        if not isinstance(items, list):
            self._file_stats(filename)["missing"] = 1
            return
        stats = self._file_stats(filename)
        before_count = len(items)
        kept: list[dict] = []
        seen_fps: set[str] = set()
        removed_non_sport = 0
        removed_dupes = 0
        telegram_file = filename == "news_telegram.json"
        for item in items:
            if not isinstance(item, dict):
                continue
            title = item.get("title") or ""
            summary = item.get("summary") or item.get("body") or item.get("full_text") or ""
            full_text = item.get("full_text") or item.get("body") or ""
            if not is_sports(title, summary, full_text, item.get("source") or ""):
                removed_non_sport += 1
                continue
            if telegram_file or item.get("source_kind") == "telegram":
                day = (item.get("published_at") or "")[:10]
                fp = item.get("fingerprint") or news_fingerprint(
                    title, primary_team(f"{title} {summary}"), day
                )
                if fp in seen_fps:
                    removed_dupes += 1
                    continue
                seen_fps.add(fp)
                item["fingerprint"] = fp
            kept.append(item)
        items = kept
        stats["items"] = len(items)
        stats["items_before_filter"] = before_count
        stats["non_sport_removed"] = removed_non_sport
        stats["dupes_removed"] = removed_dupes
        if isinstance(payload, dict):
            payload["items"] = items
            payload["count"] = len(items)
        stats.setdefault("langs", {})
        for item in items:
            present = [
                item.get(source_key) for source_key, _ in NEWS_FIELDS
                if isinstance(item.get(source_key), str)
            ]
            if all(not looks_translatable(value) for value in present):
                lang = detect_lang(clean_text(item.get("title") or item.get("text") or ""))
                item.setdefault("lang", lang)
                if isinstance(item.get("title"), str) and item.get("title"):
                    item.setdefault("title_ar", item["title"])
                summary_value = item.get("summary") if isinstance(item.get("summary"), str) else item.get("body")
                if isinstance(summary_value, str) and summary_value:
                    item.setdefault("summary_ar", summary_value[:400])
                body_value = item.get("full_text") or item.get("body") or item.get("text") or item.get("summary")
                if isinstance(body_value, str) and body_value:
                    item.setdefault("body_ar", body_value)
                stats["skipped_arabic"] += 1
                self.engine.stats["skipped_arabic"] += 1
                stats["langs"][lang] = stats["langs"].get(lang, 0) + 1
                continue
            detected = ""
            for source_key, target_key in NEWS_FIELDS:
                value = item.get(source_key)
                if not isinstance(value, str):
                    continue
                body_text, links = split_news_links(value)
                if not looks_translatable(body_text):
                    continue
                existing = item.get(target_key)
                if isinstance(existing, str) and clean_text(existing):
                    if is_arabic(existing) or clean_text(existing).lower() != clean_text(value).lower():
                        continue
                arabic, _source = self._translate_field(filename, "text", body_text)
                detected = detected or detect_lang(body_text)
                if arabic:
                    if links:
                        arabic = arabic.rstrip() + " " + " ".join(links)
                    item[target_key] = arabic
                    self._note_field(filename, target_key)
                    stats["langs"][detected] = stats["langs"].get(detected, 0) + 1
            if not item.get("title_ar"):
                item["title_ar"] = item.get("title") or ""
            if not item.get("summary_ar"):
                fallback = (item.get("body_ar") or item.get("summary") or item.get("body")
                            or item.get("title_ar") or item.get("title"))
                if isinstance(fallback, str) and fallback:
                    item["summary_ar"] = fallback[:400]
            body_source = item.get("full_text") or item.get("body") or item.get("text") or item.get("caption")
            if not item.get("body_ar") or (not body_source and is_arabic(item.get("summary_ar") or "") and not is_arabic(item.get("body_ar") or "")):
                item["body_ar"] = item.get("summary_ar") or item.get("title_ar") or item.get("title") or ""
            item["lang"] = detected or detect_lang(clean_text(item.get("title") or ""))
        write_json(path, payload)

    # -------------------------------------------------------------- المباريات

    def pass_generic(self, filename: str) -> None:
        path = DATA_DIR / filename
        payload = read_json(path)
        if payload is None:
            self._file_stats(filename)["missing"] = 1
            return
        self._file_stats(filename)["items"] = self._count_objects(payload)
        self._walk(filename, payload)
        write_json(path, payload)

    @staticmethod
    def _count_objects(node: object) -> int:
        if isinstance(node, dict):
            return 1 + sum(Runner._count_objects(value) for value in node.values())
        if isinstance(node, list):
            return sum(Runner._count_objects(value) for value in node)
        return 0

    def _walk(self, filename: str, node: object) -> None:
        if isinstance(node, dict):
            for key in list(node.keys()):
                value = node.get(key)
                if isinstance(value, str):
                    self._handle_string(filename, node, key, value)
                elif isinstance(value, (dict, list)):
                    self._walk(filename, value)
        elif isinstance(node, list):
            for entry in node:
                if isinstance(entry, (dict, list)):
                    self._walk(filename, entry)

    def _handle_string(self, filename: str, node: dict, key: str, value: str) -> None:
        if key in SKIP_FIELDS or key.endswith(("_en", "_id", "_url", "_logo", "_at")):
            return
        clean = clean_text(value)
        if not clean:
            return

        # 1) حقل عربي موجود: عربي أصلًا → نسيب، نسخة حرفية من الإنجليزي → نصلحه،
        #    قيمة مختلفة → ممنوع ندهسها
        if key in AR_FIELDS or key.endswith("_ar"):
            if is_arabic(clean) or not looks_translatable(clean):
                return
            base = key[:-3]
            base_value = node.get(base)
            is_copy = isinstance(base_value, str) and clean_text(base_value).lower() == clean.lower()
            if not is_copy:
                self.ar_left += 1
                self._file_stats(filename)["ar_fields_left"] += 1
                if len(self.ar_kept) < 60:
                    self.ar_kept.append(
                        {
                            "file": filename, "field": key, "value": clean[:120],
                            "reason": "different" if base in node else "no_source",
                        }
                    )
                return
            kind = FIELD_KIND.get(base, "name")
            arabic, _source = self._translate_field(filename, kind, clean)
            if arabic:
                node[key] = arabic
                self.ar_fixed_count += 1
                self._file_stats(filename)["ar_fields_fixed"] += 1
                self._note_field(filename, key)
                if len(self.ar_fixed) < 60:
                    self.ar_fixed.append(
                        {"file": filename, "field": key, "before": clean[:120], "after": arabic[:120]}
                    )
            return

        # 2) حقل إنجليزي مفيهوش ترجمة → نكتب الترجمة في `<key>_ar` والأصل زي ما هو
        if key not in FIELD_KIND or not looks_translatable(clean):
            return
        target = f"{key}_ar"
        if node.get(target):
            return
        arabic, _source = self._translate_field(filename, FIELD_KIND[key], clean)
        if not arabic:
            return
        node[target] = arabic
        self._note_field(filename, target)
        if self.verbose and _source != "official":
            print(f"  {filename}: {target} ← {clean[:50]}")


# ---------------------------------------------------------------- التقرير

def build_report(engine: Engine, runner: Runner, started: dt.datetime, args) -> dict:
    seconds = round((dt.datetime.now(CAIRO) - started).total_seconds(), 1)
    providers = {key: value for key, value in engine.stats["providers"].items() if value}
    issues: list[dict] = []
    if engine.stats["failed"]:
        issues.append({
            "issue": "نصوص فشلت من كل المصادر",
            "count": engine.stats["failed"],
            "detail": (engine.last_error or "")[:200],
        })
    if engine.stats["budget_stop"]:
        issues.append({
            "issue": "حد الطلبات في التشغيل الواحد اتوصل",
            "count": engine.stats["budget_stop"],
            "detail": f"--max-requests={engine.max_requests}؛ الباقي في التشغيل اللي بعده",
        })
    if runner.ar_left:
        issues.append({
            "issue": "حقول عربية فيها قيمة مش عربية ومش نسخة من الإنجليزي — اتسابت زي ما هي (مفيش دهس)",
            "count": runner.ar_left,
            "detail": "، ".join(
                f"{item['file']}:{item['field']}={item['value']}" for item in runner.ar_kept[:6]
            ),
        })
    if runner.player_null:
        issues.append({
            "issue": "أسماء لاعبين مش في القواميس العربية — null بقرار المشروع (مفيش ترجمة آلية)",
            "count": len(runner.player_null),
            "detail": "، ".join(sorted(runner.player_null)[:8]),
        })
    empty = [name for name, stats in runner.files.items() if stats.get("missing")]
    if empty:
        issues.append({
            "issue": "ملفات مش موجودة في الريبو وقت التشغيل — اتخطّت",
            "count": len(empty),
            "detail": "، ".join(empty),
        })
    return {
        "updated_at": dt.datetime.now(CAIRO).isoformat(timespec="seconds"),
        "engine": "scripts/translate.py",
        "sources_used": providers or {},
        "providers_order": ["google_unofficial", "mymemory", "libretranslate"],
        "rules": [
            "النص الأصلي ما بيتلمسش؛ الترجمة في حقل _ar لوحده",
            "حقل _ar بيتكتب لو فاضي أو نسخة حرفية من الإنجليزي؛ قيمة مختلفة بتتساب",
            "العربي الرسمي (team_names/player_names/venue_names/player_names_ar.json) قبل الآلي",
            "أسماء اللاعبين ممنوع تتترجم آليًا — null",
            "الكشف من النص: نسبة الحروف العربية أقل من 20% = أجنبي",
        ],
        "totals": {
            "texts_considered": engine.stats["texts"],
            "translated_now": engine.stats["translated"],
            "from_cache": engine.stats["from_cache"],
            "from_official_names": engine.stats["official"],
            "skipped_already_arabic": engine.stats["skipped_arabic"],
            "failed": engine.stats["failed"],
            "http_requests": engine.requests,
            "cache_entries": len(engine.cache),
            "seconds": seconds,
        },
        "files": runner.files,
        "arabic_fields_fixed": {
            "count": runner.ar_fixed_count,
            "samples_count": len(runner.ar_fixed),
            "samples": runner.ar_fixed[:20],
        },
        "arabic_fields_left_alone": {
            "count": runner.ar_left,
            "samples": runner.ar_kept[:20],
        },
        "issues": issues,
        "failures": engine.failures,
        "mode": "dry-run" if args.dry_run else "live",
    }


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="محرك ترجمة لكل المحتوى الأجنبي في ريال TV")
    parser.add_argument("--only", default="all", help="news,previews,fixtures,results أو all")
    parser.add_argument("--dry-run", action="store_true", help="قراءة بس، مفيش طلبات ولا كتابة")
    parser.add_argument("--max-requests", type=int, default=1500)
    parser.add_argument("--delay", type=float, default=0.3)
    parser.add_argument("--verbose", action="store_true")
    args = parser.parse_args(argv)

    started = dt.datetime.now(CAIRO)
    engine = Engine(
        delay=args.delay, max_requests=args.max_requests, dry_run=args.dry_run, verbose=args.verbose
    )
    names = OfficialNames(SCRIPTS_DIR, DATA_DIR)
    runner = Runner(engine, names, verbose=args.verbose)

    wanted = {part.strip() for part in args.only.split(",") if part.strip()}
    do_all = "all" in wanted

    if do_all or "news" in wanted:
        for filename in NEWS_FILES:
            runner.pass_news(filename)
    if do_all or "previews" in wanted:
        runner.pass_generic("match_previews.json")
    if do_all or "fixtures" in wanted:
        runner.pass_generic("fixtures.json")
    if do_all or "results" in wanted:
        runner.pass_generic("results_recent.json")

    engine.save_cache()
    report = build_report(engine, runner, started, args)
    if not args.dry_run:
        write_json(REPORT_PATH, report)

    totals = report["totals"]
    print(
        "ترجمة: "
        f"{totals['translated_now']} جديد · {totals['from_cache']} من الكاش · "
        f"{totals['from_official_names']} عربي رسمي · {totals['failed']} فشل · "
        f"{totals['http_requests']} طلب · {totals['seconds']}ث"
    )
    for filename, stats in runner.files.items():
        if stats.get("missing"):
            print(f"  {filename}: مش موجود — تخطي")
            continue
        print(
            f"  {filename}: ترجم {stats['translated']} · كاش {stats['from_cache']} · "
            f"رسمي {stats['official']} · فشل {stats['failed']} · "
            f"عربي أصلًا {stats['skipped_arabic']} · _ar اتصلح {stats['ar_fields_fixed']} · "
            f"_ar اتساب {stats['ar_fields_left']} · "
            f"شال مش رياضي {stats.get('non_sport_removed', 0)} · مكرر {stats.get('dupes_removed', 0)}"
        )
    if report["issues"]:
        print("مشاكل:")
        for issue in report["issues"]:
            print(f"  - {issue['issue']} ({issue['count']}): {issue['detail'][:120]}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
