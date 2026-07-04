import sys
import io
import json
import re
import pyodbc
from sentence_transformers import SentenceTransformer

sys.stdout = io.TextIOWrapper(
    sys.stdout.buffer,
    encoding="utf-8",
    errors="replace"
)

sys.stderr = io.TextIOWrapper(
    sys.stderr.buffer,
    encoding="utf-8",
    errors="replace"
)

model = SentenceTransformer("paraphrase-multilingual-MiniLM-L12-v2")

if len(sys.argv) < 4:
    print("Usage: python index_uploaded_pdf.py <pdf_filename> <pdf_path> <txt_path>")
    sys.exit(1)

pdf_filename = sys.argv[1]
pdf_path = sys.argv[2]
txt_path = sys.argv[3]

def clean_document_title(filename):
    if filename is None:
        return ""

    title = filename.strip()

    title = re.sub(r"^\d+_", "", title)

    if title.lower().endswith(".pdf"):
        title = title[:-4]

    title = title.replace("_", " ").strip()

    return title

display_title = clean_document_title(pdf_filename)

with open(txt_path, "r", encoding="utf-8") as f:
    full_text = f.read()

conn = pyodbc.connect(
    "DRIVER={ODBC Driver 17 for SQL Server};"
    "SERVER=DESKTOP-M3IPU9N;"
    "DATABASE=chatbot_rh;"
    "UID=sa;"
    "PWD=soufianedatabase2026;"
    "TrustServerCertificate=yes;"
)

cursor = conn.cursor()

cursor.execute("""
    INSERT INTO documents (title, source_pdf)
    OUTPUT INSERTED.id
    VALUES (?, ?)
""", display_title, pdf_filename)

document_id = cursor.fetchone()[0]
conn.commit()

def clean_text(text):
    if text is None:
        return ""

    cleaned = (
        text.replace("\r", "\n")
            .replace("\t", " ")
            .replace("  ", " ")
            .strip()
    )

    while "  " in cleaned:
        cleaned = cleaned.replace("  ", " ")

    return cleaned

def split_by_articles(text):
    text = clean_text(text)

    markers = [
        "المادة الأولى",
        "المادة الثانية",
        "المادة الثالثة",
        "المادة الرابعة",
        "المادة الخامسة",
        "المادة السادسة",
        "المادة السابعة",
        "المادة الثامنة",
        "المادة التاسعة",
        "المادة العاشرة",
        "المادة 1",
        "المادة 2",
        "المادة 3",
        "المادة 4",
        "المادة 5",
        "المادة 6",
        "المادة 7",
        "المادة 8",
        "المادة 9",
        "المادة 10",
        "المادة 11",
        "المادة 12",
        "المادة 13",
        "المادة 14",
        "المادة 15",
        "المادة 16",
        "المادة 17",
        "المادة 18",
        "المادة 19",
        "المادة 20",
    ]

    chunks = []
    current_title = "النصوص المستند إليها"
    current_text = ""

    lines = text.splitlines()

    for line in lines:
        line = line.strip()

        if not line:
            continue

        found_marker = None

        for marker in markers:
            if marker in line:
                found_marker = marker
                break

        if found_marker:
            if current_text.strip():
                chunks.append((current_title, current_text.strip()))

            current_title = found_marker
            current_text = line
        else:
            current_text += " " + line

    if current_text.strip():
        chunks.append((current_title, current_text.strip()))

    if len(chunks) <= 1:
        return split_fixed(text)

    return chunks

def split_fixed(text, max_chars=900, overlap=120):
    text = clean_text(text)

    chunks = []
    start = 0
    index = 1

    while start < len(text):
        end = min(start + max_chars, len(text))
        chunk = text[start:end].strip()

        if len(chunk) >= 80:
            chunks.append((f"الفقرة {index}", chunk))
            index += 1

        if end == len(text):
            break

        start = end - overlap

        if start < 0:
            start = 0

    return chunks

def is_valid_chunk(text):
    if text is None:
        return False

    txt = text.strip()

    if len(txt) < 40:
        return False

    if txt.startswith("http://") or txt.startswith("https://"):
        return False

    if "www." in txt:
        return False

    if txt.count(" ") < 4:
        return False

    return True

chunks = split_by_articles(full_text)

inserted = 0
skipped = 0

try:
    for section_title, text_full in chunks:

        if not is_valid_chunk(text_full):
            skipped += 1
            continue

        reference_label = section_title

        cursor.execute("""
            INSERT INTO text_units
            (
                document_id,
                page_number,
                unit_order,
                section_title,
                subsection_title,
                unit_type,
                text_full,
                text_clean,
                reference_label
            )
            OUTPUT INSERTED.id
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
        """,
            document_id,
            1,
            inserted + 1,
            section_title,
            None,
            "uploaded_pdf",
            text_full,
            text_full,
            reference_label
        )

        text_unit_id = cursor.fetchone()[0]
        conn.commit()

        chunk_parts = [
            f"عنوان الوثيقة: {display_title}",
            f"المرجع: {reference_label}",
            f"العنوان الفرعي: {section_title}",
            f"النص: {text_full}"
        ]

        chunk_text = "\n".join(chunk_parts)

        embedding = model.encode(chunk_text).tolist()

        cursor.execute("""
            INSERT INTO embeddings_store_clean
            (
                text_unit_id,
                document_title,
                reference_label,
                section_title,
                chunk_text,
                embedding_json
            )
            VALUES (?, ?, ?, ?, ?, ?)
        """,
            text_unit_id,
            display_title,
            reference_label,
            section_title,
            chunk_text,
            json.dumps(embedding, ensure_ascii=False)
        )

        conn.commit()

        inserted += 1

        print(f"Indexed chunk: {text_unit_id}")

    print(
        f"DONE uploaded indexing. document_id={document_id}, inserted={inserted}, skipped={skipped}"
    )

except Exception as e:
    conn.rollback()
    print("ERROR during indexing:", str(e))
    raise

finally:
    conn.close()