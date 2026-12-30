"""Edit-type counts per week for the child page chart. Observations only."""
from datetime import date, timedelta

from .models import Work, as_utc
from .refine_schemas import EditType

LABELS = {
    EditType.REVERSAL: "Letter reversals",
    EditType.PHONETIC: "Sound-based spellings",
    EditType.JOINED_SPLIT_WORD: "Words written in parts",
    EditType.SPLIT_MERGED_WORDS: "Words run together",
    EditType.MISSING_LETTER: "Missing letters",
    EditType.EXTRA_LETTER: "Extra letters",
    EditType.LETTER_ORDER: "Letter order",
    EditType.MISSING_WORD: "Missing words",
    EditType.CASE_FIX: "Capital letters",
    EditType.OTHER: "Other",
}
MAX_WEEKS = 12


def week_of(work: Work) -> date:
    day = as_utc(work.created_at).date()
    return day - timedelta(days=day.weekday())  # Monday


def weekly_trend(works: list[Work]) -> dict:
    """{weeks, works, series}. Weeks with no writing show as gaps, not zeros."""
    if not works:
        return {"weeks": [], "works": [], "series": []}
    by_week: dict[date, list[Work]] = {}
    for work in works:
        by_week.setdefault(week_of(work), []).append(work)
    last = max(by_week)
    first = max(min(by_week), last - timedelta(weeks=MAX_WEEKS - 1))
    weeks = [first + timedelta(weeks=i) for i in range((last - first).days // 7 + 1)]

    series = []
    for edit_type, label in LABELS.items():
        counts = [
            sum(w.summary.get("counts", {}).get(edit_type.value, 0) for w in by_week[week])
            if week in by_week
            else None
            for week in weeks
        ]
        if any(counts):
            series.append({"label": label, "counts": counts})
    return {
        "weeks": [f"{w.day} {w:%b}" for w in weeks],
        "works": [len(by_week.get(w, [])) for w in weeks],
        "series": series,
    }
