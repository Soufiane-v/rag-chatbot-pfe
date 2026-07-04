import json
import pyodbc
from sentence_transformers import SentenceTransformer

model = SentenceTransformer("paraphrase-multilingual-MiniLM-L12-v2")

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
    SELECT
        t.id AS text_unit_id,
        d.title AS document_title,
        t.reference_label,
        t.section_title,
        t.text_full
    FROM text_units t
    JOIN documents d ON d.id = t.document_id
""")

rows = cursor.fetchall()

def is_valid_chunk(text: str) -> bool:
    if text is None:
        return False

    txt = text.strip()

    if txt == "":
        return False

    if len(txt) < 40:
        return False

    if txt.startswith("http://") or txt.startswith("https://"):
        return False

    if "www." in txt:
        return False

    if txt.count(" ") < 4:
        return False

    return True

inserted = 0
skipped = 0

for row in rows:
    text_unit_id = row[0]
    document_title = row[1] or ""
    reference_label = row[2] or ""
    section_title = row[3] or ""
    text_full = row[4] or ""

    if not is_valid_chunk(text_full):
        skipped += 1
        continue

    # نخدمو chunk أغنى: metadata + text
    chunk_parts = []

    if document_title.strip():
        chunk_parts.append(f"عنوان الوثيقة: {document_title}")

    if reference_label.strip():
        chunk_parts.append(f"المرجع: {reference_label}")

    if section_title.strip():
        chunk_parts.append(f"العنوان الفرعي: {section_title}")

    chunk_parts.append(f"النص: {text_full.strip()}")

    chunk_text = "\n".join(chunk_parts)

    embedding = model.encode(chunk_text).tolist()

    cursor.execute("""
        INSERT INTO embeddings_store_clean
        (text_unit_id, document_title, reference_label, section_title, chunk_text, embedding_json)
        VALUES (?, ?, ?, ?, ?, ?)
    """, text_unit_id, document_title, reference_label, section_title, chunk_text, json.dumps(embedding))

    conn.commit()
    inserted += 1
    print(f"Embedded clean: {text_unit_id}")

print(f"Done. inserted={inserted}, skipped={skipped}")

conn.close()