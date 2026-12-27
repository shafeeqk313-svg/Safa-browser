package com.example.safety

/**
 * Local bilingual Urdu/English HTML page displayed permanently whenever a user
 * attempts to access a blocked visual/video social media domain.
 */
object BlockedPageHtml {

    fun build(blockedHost: String?): String {
        val safeHost = escapeHtml(blockedHost?.takeIf { it.isNotBlank() } ?: "This domain")
        return """
            <!DOCTYPE html>
            <html lang="ur" dir="rtl">
            <head>
              <meta charset="utf-8" />
              <meta name="viewport" content="width=device-width, initial-scale=1.0" />
              <title>Safa Browser — Site Blocked</title>
              <style>
                :root {
                  --bg: #F6F8F5;
                  --card: #FFFFFF;
                  --border: #D8E2DD;
                  --ink: #16221F;
                  --muted: #4F635D;
                  --primary: #0F5C4D;
                  --primary-soft: #DDECE6;
                  --warn-bg: #FBF3E8;
                  --warn-ink: #8C5A21;
                }
                @media (prefers-color-scheme: dark) {
                  :root {
                    --bg: #0E1715;
                    --card: #15221F;
                    --border: #263A35;
                    --ink: #E6EFEA;
                    --muted: #9CB3AC;
                    --primary: #7CD4C0;
                    --primary-soft: #1B3B33;
                    --warn-bg: #2C2217;
                    --warn-ink: #E2B87E;
                  }
                }
                @font-face {
                  font-family: "SafaNastaliqUrdu";
                  src: url("${SafaSafetyPolicy.INTERNAL_URDU_FONT_URL}") format("truetype"),
                       local("Noto Nastaliq Urdu"),
                       local("Jameel Noori Nastaleeq");
                  font-weight: 400 700;
                  font-display: swap;
                  unicode-range: U+0600-06FF, U+0750-077F, U+08A0-08FF, U+FB50-FDFF, U+FE70-FEFF, U+200C-200F;
                }
                * { box-sizing: border-box; margin: 0; padding: 0; }
                body {
                  font-family: "SafaNastaliqUrdu", "Noto Nastaliq Urdu", "Jameel Noori Nastaleeq", -apple-system, Roboto, sans-serif;
                  background: var(--bg);
                  color: var(--ink);
                  min-height: 100vh;
                  display: flex;
                  align-items: center;
                  justify-content: center;
                  padding: 24px;
                }
                .card {
                  background: var(--card);
                  border: 1px solid var(--border);
                  border-radius: 24px;
                  max-width: 460px;
                  width: 100%;
                  padding: 32px 24px;
                  text-align: center;
                  box-shadow: 0 8px 28px rgba(15, 92, 77, 0.08);
                }
                .badge {
                  display: inline-block;
                  background: var(--warn-bg);
                  color: var(--warn-ink);
                  font-size: 13px;
                  font-weight: 600;
                  padding: 6px 14px;
                  border-radius: 999px;
                  margin-bottom: 18px;
                  direction: ltr;
                }
                .urdu-msg {
                  font-family: "SafaNastaliqUrdu", "Noto Nastaliq Urdu", "Jameel Noori Nastaleeq", sans-serif;
                  font-size: 20px;
                  line-height: 2.15;
                  font-weight: 700;
                  color: var(--ink);
                  margin-bottom: 14px;
                }
                .english-msg {
                  font-size: 15px;
                  line-height: 1.6;
                  color: var(--muted);
                  direction: ltr;
                  margin-bottom: 22px;
                }
                .domain-pill {
                  display: inline-block;
                  direction: ltr;
                  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
                  font-size: 13px;
                  background: var(--primary-soft);
                  color: var(--primary);
                  padding: 6px 12px;
                  border-radius: 10px;
                  margin-bottom: 26px;
                  word-break: break-all;
                }
                .actions {
                  display: flex;
                  gap: 12px;
                  justify-content: center;
                  flex-wrap: wrap;
                }
                .btn {
                  display: inline-flex;
                  align-items: center;
                  justify-content: center;
                  min-height: 48px;
                  padding: 12px 22px;
                  border-radius: 14px;
                  text-decoration: none;
                  font-weight: 600;
                  font-size: 15px;
                }
                .btn-primary {
                  background: #0F5C4D;
                  color: #FFFFFF;
                }
                .btn-secondary {
                  background: var(--primary-soft);
                  color: var(--primary);
                }
                .footer {
                  margin-top: 22px;
                  font-size: 12px;
                  color: var(--muted);
                  direction: ltr;
                }
              </style>
            </head>
            <body>
              <main class="card" role="alert">
                <div class="badge">Protected by Safa Browser</div>
                <p class="urdu-msg">یہ ویب سائٹ اس براؤزر میں بند ہے۔ یہاں صرف تحریری اور علمی مواد کی اجازت ہے۔</p>
                <p class="english-msg">This website is permanently blocked in Safa Browser. Only text-based and educational content is permitted.</p>
                <div class="domain-pill">$safeHost</div>
                <div class="actions">
                  <a class="btn btn-primary" href="${SafaSafetyPolicy.INTERNAL_HOME_LINK}">واپس ہوم · Go Home</a>
                  <a class="btn btn-secondary" href="${SafaSafetyPolicy.INTERNAL_BACK_LINK}">پیچھے جائیں · Back</a>
                </div>
                <p class="footer">Permanent safety rule — cannot be disabled.</p>
              </main>
            </body>
            </html>
        """.trimIndent()
    }

    private fun escapeHtml(input: String): String = buildString(input.length) {
        for (ch in input) {
            when (ch) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&#39;")
                else -> append(ch)
            }
        }
    }
}
