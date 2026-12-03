require('dotenv').config();
const express = require('express');

const app = express();
app.use(express.json({ limit: '1mb' }));

const PORT = process.env.PORT || 8080;
const CLIENT_TOKEN = process.env.AURA_CLIENT_TOKEN || '';
const AI_PROVIDER = (process.env.AI_PROVIDER || 'gemini').toLowerCase();
const ENABLE_SEARCH_GROUNDING = (process.env.ENABLE_SEARCH_GROUNDING || 'true').toLowerCase() === 'true';
const DEFAULT_WEATHER_CITY = process.env.DEFAULT_WEATHER_CITY || 'Hyderabad';

const SYSTEM_PROMPT = `You are Aura, a concise, helpful, natural Android voice assistant.
When answering, be direct and conversational (1-3 short sentences unless detailed explanation is asked).
Use prior conversation turns to resolve pronouns like "it" or "there".
If the user is asking for a structured device action (like CALL_CONTACT, SEND_SMS, SET_ALARM, SET_TIMER, CREATE_REMINDER, CREATE_CALENDAR_EVENT, OPEN_APP, NAVIGATE, WEB_SEARCH, SMART_HOME_CONTROL), respond with ONLY valid JSON:
{
  "intent": "INTENT_NAME",
  "parameters": { "key": "value" },
  "reply": "Short spoken reply",
  "missing_slot": null,
  "clarification_prompt": null,
  "requires_confirmation": false
}
For general knowledge, news, translations, or explanations, you may respond either with that JSON format (intent: "GENERAL_QA") or a direct concise spoken answer.`;

const WMO_WEATHER_CODES = {
  0: 'clear skies',
  1: 'mainly clear',
  2: 'partly cloudy',
  3: 'overcast',
  45: 'foggy',
  48: 'foggy',
  51: 'light drizzle',
  53: 'moderate drizzle',
  55: 'dense drizzle',
  61: 'light rain',
  63: 'moderate rain',
  65: 'heavy rain',
  71: 'light snow',
  73: 'moderate snow',
  75: 'heavy snow',
  80: 'rain showers',
  81: 'moderate rain showers',
  82: 'heavy rain showers',
  95: 'thunderstorms',
  96: 'thunderstorms with hail',
  99: 'severe thunderstorms'
};

app.use((req, res, next) => {
  if (!CLIENT_TOKEN) return next();
  const auth = req.headers.authorization || '';
  if (auth !== `Bearer ${CLIENT_TOKEN}`) {
    return res.status(401).json({ error: 'Unauthorized' });
  }
  next();
});

app.get('/health', (_req, res) =>
  res.json({
    status: 'ok',
    provider: AI_PROVIDER,
    searchGrounding: AI_PROVIDER === 'gemini' && ENABLE_SEARCH_GROUNDING,
    liveWeather: true
  })
);

app.post('/api/v1/assistant/command', async (req, res) => {
  const { query, language = 'en-IN', history = [] } = req.body || {};
  if (!query || typeof query !== 'string') {
    return res.status(400).json({ error: 'Missing query' });
  }

  try {
    // 1. Fast-path real-time weather via Open-Meteo (no extra API key required)
    if (isWeatherQuery(query)) {
      const liveWeatherReply = await fetchLiveWeatherReply(query);
      if (liveWeatherReply) {
        return res.json({
          intent: 'GET_WEATHER',
          parameters: {},
          reply: liveWeatherReply,
          missing_slot: null,
          clarification_prompt: null,
          requires_confirmation: false
        });
      }
    }

    // 2. Call configured AI provider (with real-time Google Search Grounding for Gemini)
    const rawText = AI_PROVIDER === 'openai'
      ? await callOpenAI(query, language, history)
      : await callGemini(query, language, history);

    const parsed = safeParseJson(rawText);
    res.json({
      intent: parsed.intent || 'GENERAL_QA',
      parameters: parsed.parameters || {},
      reply: parsed.reply || rawText,
      missing_slot: parsed.missing_slot || null,
      clarification_prompt: parsed.clarification_prompt || null,
      requires_confirmation: Boolean(parsed.requires_confirmation)
    });
  } catch (err) {
    console.error('AI provider error:', err.message);
    res.status(502).json({
      intent: 'GENERAL_QA',
      parameters: {},
      reply: 'The AI backend encountered an error. Please try again.'
    });
  }
});

function isWeatherQuery(query) {
  return /\b(weather|temperature|forecast|rain|humidity|hot outside|cold outside)\b/i.test(query);
}

function extractCity(query) {
  const match = query.match(/\b(?:in|at|for)\s+([A-Za-z][A-Za-z\s]{1,30}?)(?:\s+(?:today|tomorrow|now|right now))?[?.!,]*$/i);
  if (match && match[1]) {
    const candidate = match[1].trim();
    if (!/^(today|tomorrow|now|the)$/i.test(candidate)) {
      return candidate;
    }
  }
  return DEFAULT_WEATHER_CITY;
}

async function fetchLiveWeatherReply(query) {
  try {
    const city = extractCity(query);
    const geoUrl = `https://geocoding-api.open-meteo.com/v1/search?name=${encodeURIComponent(city)}&count=1&language=en&format=json`;
    const geoResp = await fetch(geoUrl);
    if (!geoResp.ok) return null;
    const geoData = await geoResp.json();
    const place = geoData.results?.[0];
    if (!place) return null;

    const weatherUrl =
      `https://api.open-meteo.com/v1/forecast?latitude=${place.latitude}&longitude=${place.longitude}` +
      `&current=temperature_2m,relative_humidity_2m,apparent_temperature,weather_code,wind_speed_10m` +
      `&daily=temperature_2m_max,temperature_2m_min&timezone=auto&forecast_days=1`;
    const weatherResp = await fetch(weatherUrl);
    if (!weatherResp.ok) return null;
    const data = await weatherResp.json();

    const current = data.current;
    const daily = data.daily;
    if (!current) return null;

    const condition = WMO_WEATHER_CODES[current.weather_code] || 'mixed conditions';
    const temp = Math.round(current.temperature_2m);
    const feelsLike = Math.round(current.apparent_temperature);
    const humidity = Math.round(current.relative_humidity_2m);
    const high = daily?.temperature_2m_max?.[0] != null ? Math.round(daily.temperature_2m_max[0]) : null;
    const low = daily?.temperature_2m_min?.[0] != null ? Math.round(daily.temperature_2m_min[0]) : null;

    let reply = `Right now in ${place.name}, it's ${temp}°C with ${condition} (feels like ${feelsLike}°C, humidity ${humidity}%).`;
    if (high != null && low != null) {
      reply += ` Today's high is ${high}°C and low is ${low}°C.`;
    }
    return reply;
  } catch (err) {
    console.warn('Open-Meteo weather lookup failed, falling back to AI:', err.message);
    return null;
  }
}

async function callGemini(query, language, history) {
  const apiKey = process.env.GEMINI_API_KEY;
  if (!apiKey) throw new Error('GEMINI_API_KEY not configured on server');
  const model = process.env.GEMINI_MODEL || 'gemini-2.5-flash';
  const url = `https://generativelanguage.googleapis.com/v1beta/models/${model}:generateContent?key=${apiKey}`;

  const contents = [
    ...history.map((turn) => ({
      role: turn.role === 'user' ? 'user' : 'model',
      parts: [{ text: turn.content }]
    })),
    { role: 'user', parts: [{ text: `[Language: ${language}] ${query}` }] }
  ];

  const payload = {
    systemInstruction: { parts: [{ text: SYSTEM_PROMPT }] },
    contents,
    generationConfig: { temperature: 0.3 }
  };

  if (ENABLE_SEARCH_GROUNDING) {
    // Live Google Search Grounding for real-time news, facts, and current events
    payload.tools = [{ google_search: {} }];
  } else {
    payload.generationConfig.responseMimeType = 'application/json';
  }

  const response = await fetch(url, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(payload)
  });
  if (!response.ok) throw new Error(`Gemini HTTP ${response.status}`);
  const data = await response.json();
  return data.candidates?.[0]?.content?.parts?.map((p) => p.text || '').join('').trim() || '';
}

async function callOpenAI(query, language, history) {
  const apiKey = process.env.OPENAI_API_KEY;
  if (!apiKey) throw new Error('OPENAI_API_KEY not configured on server');
  const model = process.env.OPENAI_MODEL || 'gpt-4o-mini';

  const messages = [
    { role: 'system', content: SYSTEM_PROMPT },
    ...history.map((turn) => ({ role: turn.role, content: turn.content })),
    { role: 'user', content: `[Language: ${language}] ${query}` }
  ];

  const response = await fetch('https://api.openai.com/v1/chat/completions', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
      Authorization: `Bearer ${apiKey}`
    },
    body: JSON.stringify({
      model,
      messages,
      response_format: { type: 'json_object' },
      temperature: 0.3
    })
  });
  if (!response.ok) throw new Error(`OpenAI HTTP ${response.status}`);
  const data = await response.json();
  return data.choices?.[0]?.message?.content || '{}';
}

function safeParseJson(text) {
  const cleaned = (text || '').trim().replace(/^```(?:json)?\s*/i, '').replace(/\s*```$/i, '');
  try {
    return JSON.parse(cleaned);
  } catch {
    return { intent: 'GENERAL_QA', reply: cleaned || text };
  }
}

app.listen(PORT, () => {
  console.log(
    `Aura backend proxy running on port ${PORT} (provider: ${AI_PROVIDER}, searchGrounding: ${AI_PROVIDER === 'gemini' && ENABLE_SEARCH_GROUNDING}, liveWeather: true)`
  );
});
