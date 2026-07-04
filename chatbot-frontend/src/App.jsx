import { useEffect, useRef, useState } from "react";
import "./App.css";

function App() {
  const [question, setQuestion] = useState("");
  const [messages, setMessages] = useState([]);
  const [loading, setLoading] = useState(false);
  const [chatHistory, setChatHistory] = useState([]);
  const [listening, setListening] = useState(false);
  const [speakingIndex, setSpeakingIndex] = useState(null);
  const [uploading, setUploading] = useState(false);

  const messagesEndRef = useRef(null);
  const recognitionRef = useRef(null);
  const fileInputRef = useRef(null);

  useEffect(() => {
    messagesEndRef.current?.scrollIntoView({
      behavior: "smooth"
    });
  }, [messages, loading]);

  useEffect(() => {
    const SpeechRecognition =
      window.SpeechRecognition || window.webkitSpeechRecognition;

    if (SpeechRecognition) {
      const recognition = new SpeechRecognition();

      recognition.lang = "ar";
      recognition.continuous = false;
      recognition.interimResults = false;

      recognition.onresult = (event) => {
        const text = event.results[0][0].transcript;
        setQuestion(text);
        setListening(false);
      };

      recognition.onerror = () => {
  setListening(false);
  alert("وقع مشكل فالتسجيل الصوتي. جرّب مرة أخرى.");
};

      recognition.onend = () => {
        setListening(false);
      };

      recognitionRef.current = recognition;
    }
  }, []);

  useEffect(() => {
    return () => {
      if ("speechSynthesis" in window) {
        window.speechSynthesis.cancel();
      }
    };
  }, []);

  const startVoice = () => {
    if (!recognitionRef.current) {
      alert("المتصفح ديالك ما كيدعمش التسجيل الصوتي. جرّب Google Chrome.");
      return;
    }

    if (listening) {
      recognitionRef.current.stop();
      setListening(false);
      return;
    }

    setListening(true);
    recognitionRef.current.start();
  };

  const uploadPdf = async (e) => {
    const file = e.target.files[0];

    if (!file) return;

    if (file.type !== "application/pdf") {
      alert("اختار ملف PDF فقط");
      e.target.value = "";
      return;
    }

    const formData = new FormData();
    formData.append("file", file);

    setUploading(true);

    try {
      const response = await fetch("http://localhost:8080/api/upload", {
        method: "POST",
        body: formData
      });

      const result = await response.text();

      if (!response.ok) {
        alert(result || "وقع مشكل أثناء رفع الملف");
        return;
      }

      alert("تم رفع الوثيقة بنجاح. يمكنك الآن طرح أسئلة حولها.");
    } catch (error) {
      alert("وقع مشكل أثناء الاتصال بالخادم");
    } finally {
      setUploading(false);
      e.target.value = "";
    }
  };

  const speakAnswer = (text, index) => {
    if (!("speechSynthesis" in window)) {
      alert("المتصفح ديالك ما كيدعمش قراءة الصوت.");
      return;
    }

    if (speakingIndex === index) {
      window.speechSynthesis.cancel();
      setSpeakingIndex(null);
      return;
    }

    window.speechSynthesis.cancel();

    const utterance = new SpeechSynthesisUtterance(text);
    utterance.lang = "ar-MA";
    utterance.rate = 0.9;
    utterance.pitch = 1;
    utterance.volume = 1;

    const voices = window.speechSynthesis.getVoices();
    const arabicVoice = voices.find(v =>
      v.lang?.toLowerCase().startsWith("ar")
    );

    if (arabicVoice) {
      utterance.voice = arabicVoice;
    }

    utterance.onend = () => {
      setSpeakingIndex(null);
    };

    utterance.onerror = () => {
      setSpeakingIndex(null);
    };

    setSpeakingIndex(index);
    window.speechSynthesis.speak(utterance);
  };

  const sendQuestion = async () => {
    if (!question.trim()) return;

    const currentQuestion = question.trim();

    setChatHistory(prev => {
      const exists = prev.some(chat => chat.title === currentQuestion);

      if (exists) return prev;

      return [
        {
          id: Date.now(),
          title:
            currentQuestion.length > 35
              ? currentQuestion.substring(0, 35) + "..."
              : currentQuestion
        },
        ...prev
      ];
    });

    setMessages(prev => [
      ...prev,
      {
        type: "user",
        text: currentQuestion
      }
    ]);

    setQuestion("");
    setLoading(true);

    try {
      const response = await fetch("http://localhost:8080/api/chat", {
        method: "POST",
        headers: {
          "Content-Type": "application/json"
        },
        body: JSON.stringify({
          question: currentQuestion
        })
      });

      const data = await response.json();

      setMessages(prev => [
        ...prev,
        {
          type: "bot",
          answer: data.answer,
          source: data.source,
          sectionTitle: data.sectionTitle,
          referenceLabel: data.referenceLabel,
          documentUrl: data.documentUrl
        }
      ]);
    } catch {
      setMessages(prev => [
        ...prev,
        {
          type: "bot",
          answer: "وقع مشكل أثناء الاتصال بالخادم."
        }
      ]);
    }

    setLoading(false);
  };

  const newChat = () => {
    if ("speechSynthesis" in window) {
      window.speechSynthesis.cancel();
    }

    setSpeakingIndex(null);
    setMessages([]);
    setQuestion("");
  };

  const handleKeyDown = (e) => {
    if (e.key === "Enter") {
      sendQuestion();
    }
  };

  return (
    <div className="app">
      <aside className="sidebar">
        <div className="brand">
          <div className="brand-text">
            <h3>الأكاديمية</h3>
            <p>المساعد الرقمي</p>
          </div>

          <img src="/images/logo-academie.png" alt="logo" />
        </div>

        <button className="new-chat" onClick={newChat}>
          + محادثة جديدة
        </button>

        <div className="history-title">المحادثات الأخيرة</div>

        <div className="history-list">
          {chatHistory.length === 0 && (
            <div className="history-empty">لا توجد محادثات بعد</div>
          )}

          {chatHistory.map(chat => (
            <div key={chat.id} className="history-item">
              {chat.title}
            </div>
          ))}
        </div>
      </aside>

      <main className="chat-main">
        <header className="topbar">
          <h1>المساعد الرقمي للأكاديمية</h1>
          <p>
            الأكاديمية الجهوية للتربية والتكوين
            لجهة الرباط سلا القنيطرة
          </p>
        </header>

        <section className="messages">
          {messages.length === 0 && (
            <div className="welcome">
              <img src="/images/logo-academie.png" alt="logo" />
              <h2>مرحبا بك</h2>
              <p>اكتب سؤالك أو استعمل التسجيل الصوتي</p>
            </div>
          )}

          {messages.map((msg, index) => (
            <div key={index} className={`row ${msg.type}`}>
              <div className="bubble fade-in">
                {msg.type === "user" ? (
                  msg.text
                ) : (
                  <>
                    <div className="answer">{msg.answer}</div>

                    <button
                      type="button"
                      className={`speak-btn ${speakingIndex === index ? "speaking" : ""}`}
                      onClick={() => speakAnswer(msg.answer, index)}
                      title="قراءة الجواب صوتياً"
                    >
                      {speakingIndex === index ? "⏹ إيقاف الصوت" : "🔊 قراءة الجواب"}
                    </button>

                    {msg.source && (
                      <div className="source">
                        <div className="source-line">
                          📄 <strong>الوثيقة:</strong> {msg.source}
                        </div>

                        {msg.sectionTitle && (
                          <div className="source-line">
                            📑 <strong>القسم:</strong> {msg.sectionTitle}
                          </div>
                        )}

                        {msg.referenceLabel && (
                          <div className="source-line">
                            🏷 <strong>المرجع:</strong> {msg.referenceLabel}
                          </div>
                        )}
                      </div>
                    )}

                    {msg.documentUrl && (
                      <a
                        href={msg.documentUrl}
                        target="_blank"
                        rel="noreferrer"
                        className="pdf-btn"
                      >
                        فتح الوثيقة المرجعية
                      </a>
                    )}
                  </>
                )}
              </div>
            </div>
          ))}

          {loading && (
            <div className="row bot">
              <div className="bubble loading-bubble">
                <div className="typing">
                  <span></span>
                  <span></span>
                  <span></span>
                </div>

                <div className="loading-text">
                  جاري معالجة السؤال...
                </div>
              </div>
            </div>
          )}

          <div ref={messagesEndRef}></div>
        </section>

        <footer className="composer">
          <button
            type="button"
            className={`mic-btn ${listening ? "listening" : ""}`}
            onClick={startVoice}
            title="تسجيل صوتي"
          >
            {listening ? "⏹" : "🎤"}
          </button>

          <input
            type="file"
            accept="application/pdf"
            ref={fileInputRef}
            onChange={uploadPdf}
            style={{ display: "none" }}
          />

          <button
            type="button"
            className="upload-btn"
            onClick={() => fileInputRef.current.click()}
            disabled={uploading}
            title="رفع وثيقة PDF"
          >
            {uploading ? "..." : "📎"}
          </button>

          <input
            type="text"
            placeholder={listening ? "جاري الاستماع..." : "اكتب سؤالك هنا..."}
            value={question}
            onChange={(e) => setQuestion(e.target.value)}
            onKeyDown={handleKeyDown}
          />

          <button onClick={sendQuestion}>إرسال</button>
        </footer>
      </main>
    </div>
  );
}

export default App;