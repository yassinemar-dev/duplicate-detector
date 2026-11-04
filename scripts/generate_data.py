#!/usr/bin/env python3
"""Generate synthetic customers and seed duplicates for the duplicate detector.

Output: datasets/customers.csv

The file contains 800 distinct customers followed by 150 deliberately noisy
duplicates. Each duplicate keeps a pointer (original_id) to the customer it was
derived from, so the future matching pipeline has ground truth to evaluate.
Embeddings are intentionally left out: they are produced later by Ollama.
"""

from __future__ import annotations

import csv
import random
import re
import unicodedata
from pathlib import Path

from faker import Faker

SEED = 42
N_DISTINCT = 800
N_DUPLICATES = 150
OUTPUT = Path(__file__).resolve().parent.parent / "datasets" / "customers.csv"

fake = Faker("fr_FR")

MOROCCAN_FIRST_NAMES = [
    "Youssef", "Hamza", "Mehdi", "Amine", "Ayoub", "Anas", "Reda", "Soufiane",
    "Omar", "Yassine", "Karim", "Ilyas", "Zakaria", "Bilal", "Adam", "Salma",
    "Imane", "Fatima", "Zahra", "Aya", "Nour", "Sara", "Meryem", "Sanae",
    "Hind", "Chaimae", "Ghita", "Lina", "Malak", "Khalid", "Rachid", "Nadia",
]

MOROCCAN_LAST_NAMES = [
    "El Amrani", "Benali", "Alaoui", "Bennani", "Chakir", "El Idrissi",
    "Bouazza", "Lahlou", "Mansouri", "Berrada", "Ezzahraoui", "Tazi", "Fassi",
    "Kabbaj", "Naciri", "Ouahbi", "Sefrioui", "Belhaj", "Daoudi", "Haddadi",
    "Zerouali", "El Fassi", "Benjelloun", "Ait Taleb",
]

FRENCH_CITIES = [
    "Paris", "Marseille", "Lyon", "Toulouse", "Nice", "Nantes", "Montpellier",
    "Strasbourg", "Bordeaux", "Lille", "Rennes", "Reims", "Le Havre",
    "Saint-Étienne", "Toulon", "Grenoble", "Dijon", "Angers", "Nîmes",
    "Villeurbanne", "Clermont-Ferrand", "Le Mans", "Aix-en-Provence", "Brest",
]

MOROCCAN_CITIES = [
    "Casablanca", "Rabat", "Marrakech", "Fès", "Tanger", "Agadir", "Meknès",
    "Oujda", "Kénitra", "Tétouan", "Salé", "Essaouira",
]

EMAIL_DOMAINS = [
    "gmail.com", "outlook.fr", "yahoo.fr", "hotmail.fr", "laposte.net",
    "mail.ma", "menara.ma",
]

DOMAIN_VARIANTS = {
    "gmail.com": "googlemail.com",
    "outlook.fr": "outlook.com",
    "yahoo.fr": "yahoo.com",
    "hotmail.fr": "hotmail.com",
    "laposte.net": "laposte.fr",
    "mail.ma": "gmail.com",
    "menara.ma": "menara.net",
}

STREET_ABBREVIATIONS = [
    (r"\bRue\b", "R."),
    (r"\bAvenue\b", "Av."),
    (r"\bBoulevard\b", "Bd"),
    (r"\bPlace\b", "Pl."),
    (r"\bChemin\b", "Ch."),
    (r"\bImpasse\b", "Imp."),
    (r"\bAllée\b", "All."),
    (r"\bRoute\b", "Rte"),
    (r"\bPassage\b", "Pass."),
]

ADDRESS_PARTICLES = [
    r"\bde la\b", r"\bde l'", r"\bdu\b", r"\bdes\b", r"\bde\b",
]

rng = random.Random(SEED)
Faker.seed(SEED)


def strip_accents(value: str) -> str:
    """Return *value* without diacritics (é -> e, ç -> c, ...)."""
    value = value.replace("œ", "oe").replace("Œ", "OE")
    decomposed = unicodedata.normalize("NFKD", value)
    return "".join(char for char in decomposed if not unicodedata.combining(char))


def slugify(value: str) -> str:
    value = strip_accents(value).lower().replace("'", "").replace("’", "")
    value = re.sub(r"[^a-z0-9]+", "", value)
    return value or "client"


def typo_word(word: str) -> str:
    """Introduce one small, realistic typo into a word."""
    if len(word) < 3:
        return word + rng.choice("xyz")

    index = rng.randrange(1, len(word) - 1)
    operation = rng.choice(["delete", "insert", "substitute", "transpose"])

    if operation == "delete":
        return word[:index] + word[index + 1:]
    if operation == "insert":
        return word[:index] + rng.choice("abcdefghijklmnopqrstuvwxyz") + word[index:]
    if operation == "substitute":
        return word[:index] + rng.choice("abcdefghijklmnopqrstuvwxyz") + word[index + 1:]
    return word[:index] + word[index + 1] + word[index] + word[index + 2:]


def typo_name(name: str) -> str:
    words = name.split()
    index = rng.randrange(len(words))
    words[index] = typo_word(words[index])
    return " ".join(words)


def noisy_name(name: str) -> str:
    """Return a realistic duplicate variant of a full name."""
    for _ in range(12):
        mode = rng.choice(["typo", "swap", "no_accent", "no_accent_typo"])

        if mode == "swap":
            parts = name.split()
            if len(parts) < 2:
                continue
            candidate = " ".join(parts[1:] + [parts[0]])
        elif mode == "no_accent":
            candidate = strip_accents(name)
        elif mode == "no_accent_typo":
            candidate = typo_name(strip_accents(name))
        else:
            candidate = typo_name(name)

        if candidate != name:
            return candidate

    return typo_name(name)


def random_phone() -> str:
    if rng.random() < 0.72:
        prefix = rng.choice(["06", "07"])
    else:
        prefix = rng.choice(["01", "02", "03", "04", "05", "09"])

    blocks = [f"{rng.randint(0, 99):02d}" for _ in range(4)]
    local = f"{prefix} {' '.join(blocks)}"

    if rng.random() < 0.15:
        return alternate_phone(local)
    return local


def alternate_phone(phone: str) -> str:
    """Switch between local (06 ...), +33 and +212 phone formatting."""
    digits = re.sub(r"\D", "", phone)

    if digits.startswith("212"):
        national = digits[3:]
        international = False
    elif digits.startswith("33"):
        national = digits[2:]
        international = True
    elif digits.startswith("0"):
        national = digits[1:]
        international = False
    else:
        national = digits
        international = False

    national = (national + "000000000")[:9]

    if digits.startswith("212"):
        return rng.choice([
            f"0{national[0]} {national[1:3]} {national[3:5]} {national[5:7]} {national[7:9]}",
            f"0{national}",
        ])

    if national[0] in "67":
        return rng.choice([
            f"+212 {national[0]} {national[1:3]} {national[3:5]} {national[5:7]} {national[7:9]}",
            f"+212{national}",
        ])

    if international:
        return rng.choice([
            f"0{national[0]} {national[1:3]} {national[3:5]} {national[5:7]} {national[7:9]}",
            f"0{national}",
        ])

    return rng.choice([
        f"+33 {national[0]} {national[1:3]} {national[3:5]} {national[5:7]} {national[7:9]}",
        f"+33{national}",
    ])


def abbreviate_address(address: str) -> str:
    """Shorten an address the way people do when filling a form quickly."""
    result = address
    operations = rng.sample(["abbreviate", "drop_particle"], k=rng.choice([1, 1, 2]))

    if "abbreviate" in operations:
        for pattern, replacement in STREET_ABBREVIATIONS:
            updated = re.sub(pattern, replacement, result, count=1, flags=re.IGNORECASE)
            if updated != result:
                result = updated
                break

    if "drop_particle" in operations:
        for pattern in ADDRESS_PARTICLES:
            updated = re.sub(pattern, "", result, count=1, flags=re.IGNORECASE)
            if updated != result:
                result = updated
                break

    result = re.sub(r"\s{2,}", " ", result).strip()

    if result == address:
        # If the random operations had nothing to act on, abbreviate the
        # street type instead of truncating the street name itself.
        for pattern, replacement in STREET_ABBREVIATIONS:
            updated = re.sub(pattern, replacement, address, count=1, flags=re.IGNORECASE)
            if updated != address:
                return re.sub(r"\s{2,}", " ", updated).strip()

    return result


def make_email(first_name: str, last_name: str, used_emails: set[str]) -> str:
    local = f"{slugify(first_name)}.{slugify(last_name)}"
    domain = rng.choice(EMAIL_DOMAINS)
    candidate = f"{local}@{domain}"
    suffix = 2

    while candidate in used_emails:
        candidate = f"{local}{suffix}@{domain}"
        suffix += 1

    used_emails.add(candidate)
    return candidate


def noisy_email(email: str, used_emails: set[str]) -> str:
    """Return a small variation of *email* that is not already taken."""
    local, domain = email.split("@", 1)
    candidates: list[str] = []

    if "." in local:
        candidates.append(local.replace(".", "-", 1) + "@" + domain)
        candidates.append(local.replace(".", "", 1) + "@" + domain)
    if len(local) > 2:
        candidates.append(local[0] + "." + local[1:] + "@" + domain)
    candidates.append(f"{local}+1@{domain}")
    if domain in DOMAIN_VARIANTS:
        candidates.append(f"{local}@{DOMAIN_VARIANTS[domain]}")

    rng.shuffle(candidates)
    for candidate in candidates:
        if candidate != email and candidate not in used_emails:
            used_emails.add(candidate)
            return candidate

    suffix = 2
    while True:
        candidate = f"{local}+{suffix}@{domain}"
        if candidate not in used_emails:
            used_emails.add(candidate)
            return candidate
        suffix += 1


def make_identity() -> tuple[str, str, str, bool]:
    moroccan = rng.random() < 0.30

    if moroccan:
        first_name = rng.choice(MOROCCAN_FIRST_NAMES)
        last_name = rng.choice(MOROCCAN_LAST_NAMES)
        city = rng.choice(MOROCCAN_CITIES)
    else:
        first_name = fake.first_name()
        last_name = fake.last_name()
        city = rng.choice(FRENCH_CITIES)

    return first_name, last_name, city, moroccan


def build_originals() -> tuple[list[dict], set[str], set[str]]:
    used_emails: set[str] = set()
    used_phones: set[str] = set()
    customers: list[dict] = []

    for customer_id in range(1, N_DISTINCT + 1):
        first_name, last_name, city, moroccan = make_identity()
        full_name = f"{first_name} {last_name}"

        phone = random_phone()
        while phone in used_phones:
            phone = random_phone()
        used_phones.add(phone)

        customers.append({
            "id": customer_id,
            "full_name": full_name,
            "email": make_email(first_name, last_name, used_emails),
            "phone": phone,
            "address": fake.street_address(),
            "city": city,
            "is_seed_duplicate": "false",
            "original_id": "",
        })

    build_originals.used_emails = used_emails
    build_originals.used_phones = used_phones
    return customers, used_emails, used_phones


def build_duplicates(
    originals: list[dict], used_emails: set[str], used_phones: set[str]
) -> list[dict]:
    used_emails = set(used_emails)
    used_phones = set(used_phones)
    duplicates: list[dict] = []

    sources = rng.sample(originals, N_DUPLICATES)

    for offset, original in enumerate(sources, start=1):
        phone = alternate_phone(original["phone"])
        attempts = 0
        while phone in used_phones and attempts < 10:
            phone = alternate_phone(original["phone"])
            attempts += 1
        used_phones.add(phone)

        duplicates.append({
            "id": N_DISTINCT + offset,
            "full_name": noisy_name(original["full_name"]),
            "email": noisy_email(original["email"], used_emails),
            "phone": phone,
            "address": abbreviate_address(original["address"]),
            "city": strip_accents(original["city"]) if rng.random() < 0.20 else original["city"],
            "is_seed_duplicate": "true",
            "original_id": original["id"],
        })

    return duplicates


def main() -> None:
    originals, used_emails, used_phones = build_originals()
    duplicates = build_duplicates(originals, used_emails, used_phones)
    rows = originals + duplicates

    OUTPUT.parent.mkdir(parents=True, exist_ok=True)

    fieldnames = [
        "id", "full_name", "email", "phone", "address", "city",
        "is_seed_duplicate", "original_id",
    ]

    with OUTPUT.open("w", encoding="utf-8", newline="") as handle:
        writer = csv.DictWriter(handle, fieldnames=fieldnames)
        writer.writeheader()
        writer.writerows(rows)

    print(
        f"Wrote {len(rows)} customers to {OUTPUT} "
        f"({len(originals)} originals, {len(duplicates)} seed duplicates)"
    )


if __name__ == "__main__":
    main()
