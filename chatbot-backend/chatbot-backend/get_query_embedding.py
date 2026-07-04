import sys
import json
from sentence_transformers import SentenceTransformer

model = SentenceTransformer("paraphrase-multilingual-MiniLM-L12-v2")

question = sys.argv[1]

embedding = model.encode(question).tolist()

sys.stdout.write(json.dumps(embedding))