"""
طبقة البيانات — المرحلة صفر.

بتجمع بيانات حقيقية بس، من مصادر مجانية، وتنشرها كملفات JSON في docs/data/.
التطبيق بيقرا الملفات دي بدل ما يضرب عشر مواقع من جهاز ضعيف.

ممنوع كتابة أي بيانات مش موجودة: لو مصدر رجع فاضي أو فشل، الملف القديم بيفضل زي ما هو.
"""

from __future__ import annotations

import datetime as dt
import json
import pathlib
import urllib.parse
import urllib.request

LATITUDE = 28.4993
LONGITUDE = 30.7996
TIMEZONE = "Africa/Cairo"
CITY = "سقولة، بني مزار"
OUT_DIR = pathlib.Path("docs/data")

WEATHER_CODES = {
    0: "صافي",
    1: "صافي إلى حد كبير",
    2: "غيوم متفرقة",
    3: "غيوم",
    45: "شبورة",
    48: "شبورة متجمدة",
    51: "رذاذ خفيف",
    53: "رذاذ",
    55: "رذاذ كثيف",
    61: "مطر خفيف",
    63: "مطر",
    65: "مطر غزير",
    71: "ثلج خفيف",
    73: "ثلج",
    75: "ثلج كثيف",
    80: "زخات مطر خفيفة",
    81: "زخات مطر",
    82: "زخات مطر قوية",
    95: "عاصفة رعدية",
    96: "عاصفة رعدية مع برَد",
}

ARABIC_DAYS = {
    0: "الاتنين",
    1: "التلات",
    2: "الأربع",
    3: "الخميس",
    4: "الجمعة",
    5: "السبت",
    6: "الحد",
}


def fetch_json(url: str) -> dict:
    request = urllib.request.Request(url, headers={"User-Agent": "saqoula-tv-data/1.0"})
    with urllib.request.urlopen(request, timeout=45) as response:
        return json.loads(response.read().decode("utf-8"))


def write_json(name: str, payload: dict) -> None:
    OUT_DIR.mkdir(parents=True, exist_ok=True)
    path = OUT_DIR / name
    path.write_text(json.dumps(payload, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(f"wrote {path}")


def collect_prayer_times(now: dt.datetime) -> None:
    date = now.strftime("%d-%m-%Y")
    query = urllib.parse.urlencode(
        {
            "latitude": LATITUDE,
            "longitude": LONGITUDE,
            "method": 5,
        }
    )
    url = f"https://api.aladhan.com/v1/timings/{date}?{query}"
    data = fetch_json(url)
    timings = data["data"]["timings"]
    write_json(
        "prayer_times.json",
        {
            "city": CITY,
            "latitude": LATITUDE,
            "longitude": LONGITUDE,
            "method": data["data"]["meta"]["method"]["name"],
            "date": now.strftime("%Y-%m-%d"),
            "source": "aladhan.com",
            "fetched_at": now.isoformat(),
            "times": {
                "الفجر": timings["Fajr"],
                "الشروق": timings["Sunrise"],
                "الظهر": timings["Dhuhr"],
                "العصر": timings["Asr"],
                "المغرب": timings["Maghrib"],
                "العشاء": timings["Isha"],
            },
        },
    )


def collect_weather(now: dt.datetime) -> None:
    query = urllib.parse.urlencode(
        {
            "latitude": LATITUDE,
            "longitude": LONGITUDE,
            "current": "temperature_2m,weather_code",
            "daily": "temperature_2m_max,temperature_2m_min",
            "timezone": TIMEZONE,
            "forecast_days": 5,
        }
    )
    url = f"https://api.open-meteo.com/v1/forecast?{query}"
    data = fetch_json(url)
    current = data["current"]
    daily = data["daily"]
    forecast = []
    for index, day in enumerate(daily["time"]):
        date = dt.date.fromisoformat(day)
        label = "النهاردة" if index == 0 else ARABIC_DAYS[date.weekday()]
        forecast.append(
            {
                "day": label,
                "high": round(daily["temperature_2m_max"][index]),
                "low": round(daily["temperature_2m_min"][index]),
            }
        )
    write_json(
        "weather.json",
        {
            "city": CITY,
            "latitude": LATITUDE,
            "longitude": LONGITUDE,
            "source": "open-meteo.com",
            "fetched_at": now.isoformat(),
            "now": {
                "temp_c": round(current["temperature_2m"]),
                "condition": WEATHER_CODES.get(current["weather_code"], "غير معروف"),
            },
            "forecast": forecast,
        },
    )


def main() -> None:
    now = dt.datetime.now(dt.timezone(dt.timedelta(hours=2)))
    failures = []
    for name, collector in (("prayer_times", collect_prayer_times), ("weather", collect_weather)):
        try:
            collector(now)
        except Exception as error:  # noqa: BLE001 - أي فشل في مصدر مبيوقفش الباقي
            print(f"{name} failed: {error}")
            failures.append(name)

    write_json(
        "meta.json",
        {
            "updated_at": now.isoformat(),
            "failed": failures,
            "status": "ok" if not failures else "partial",
        },
    )


if __name__ == "__main__":
    main()
