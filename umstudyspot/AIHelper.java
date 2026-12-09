package umstudyspot;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.PrintWriter;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Scanner;

/**
 * Handles LLM API communication using java.net.HttpURLConnection and manual JSON
 * building/parsing (strictly using String.indexOf() and String.substring()).
 * Supports both Anthropic Messages API (e.g. Ilmu AI /anthropic/v1/messages)
 * and OpenAI Chat Completions API.
 * Logs every AI request and response to ai_log.txt.
 */
public class AIHelper {

    private static final String CONFIG_FILE = "config.txt";
    private static final String LOG_FILE = "ai_log.txt";
    private static final String SYSTEM_PROMPT =
            "You are Study4UM AI, a helpful campus study advisor for Universiti Malaya students. "
            + "Recommend the best 2-3 spaces from the provided list with clear reasons.";

    /**
     * Sends a prompt to the configured LLM endpoint and returns the assistant content.
     */
    public static String ask(String prompt) throws AIServiceException {
        String apiKey = "";
        String apiUrl = "";
        String model = "";

        File cfg = new File(CONFIG_FILE);
        if (cfg.exists()) {
            try (Scanner sc = new Scanner(cfg)) {
                while (sc.hasNextLine()) {
                    String line = sc.nextLine().trim();
                    if (line.isEmpty() || line.startsWith("#")) {
                        continue;
                    }
                    int eq = line.indexOf('=');
                    if (eq == -1) {
                        continue;
                    }
                    String key = line.substring(0, eq).trim();
                    String val = line.substring(eq + 1).trim();
                    if (key.equals("API_KEY") || key.equals("ANTHROPIC_API_KEY")) {
                        apiKey = val;
                    } else if (key.equals("API_URL") || key.equals("ANTHROPIC_BASE_URL")) {
                        apiUrl = val;
                    } else if (key.equals("MODEL") || key.equals("ANTHROPIC_MODEL")) {
                        model = val;
                    }
                }
            } catch (IOException e) {
                throw new AIServiceException("Unable to read " + CONFIG_FILE + ": " + e.getMessage(), e);
            }
        }

        // Optional fallback to system environment variables if not set in config.txt
        if (apiKey.isEmpty() || apiKey.startsWith("your_")) {
            String envKey = System.getenv("ANTHROPIC_API_KEY");
            if (envKey != null && !envKey.trim().isEmpty()) {
                apiKey = envKey.trim();
            }
        }
        if (apiUrl.isEmpty()) {
            String envUrl = System.getenv("ANTHROPIC_BASE_URL");
            if (envUrl != null && !envUrl.trim().isEmpty()) {
                apiUrl = envUrl.trim();
            }
        }
        if (model.isEmpty()) {
            String envModel = System.getenv("ANTHROPIC_MODEL");
            if (envModel != null && !envModel.trim().isEmpty()) {
                model = envModel.trim();
            }
        }

        if (apiKey.isEmpty() || apiKey.startsWith("your_")) {
            throw new AIServiceException("API_KEY in " + CONFIG_FILE + " (or ANTHROPIC_API_KEY env) is not configured.");
        }
        if (apiUrl.isEmpty()) {
            throw new AIServiceException("API_URL in " + CONFIG_FILE + " is missing.");
        }

        // Normalize Anthropic base URL (e.g. https://api.ilmu.ai/anthropic -> .../v1/messages)
        if (apiUrl.endsWith("/")) {
            apiUrl = apiUrl.substring(0, apiUrl.length() - 1);
        }
        boolean isAnthropic = apiUrl.toLowerCase().contains("anthropic") || apiUrl.endsWith("/v1/messages");
        if (isAnthropic && !apiUrl.endsWith("/v1/messages")) {
            apiUrl = apiUrl + "/v1/messages";
        }

        if (model.isEmpty()) {
            model = isAnthropic ? "ilmu-glm-5.3" : "gpt-4o-mini";
        }

        String jsonBody;
        if (isAnthropic) {
            jsonBody = "{"
                    + "\"model\":\"" + escapeJson(model) + "\","
                    + "\"max_tokens\":1024,"
                    + "\"system\":\"" + escapeJson(SYSTEM_PROMPT) + "\","
                    + "\"messages\":["
                    + "{\"role\":\"user\",\"content\":\"" + escapeJson(prompt) + "\"}"
                    + "]"
                    + "}";
        } else {
            jsonBody = "{"
                    + "\"model\":\"" + escapeJson(model) + "\","
                    + "\"messages\":["
                    + "{\"role\":\"system\",\"content\":\"" + escapeJson(SYSTEM_PROMPT) + "\"},"
                    + "{\"role\":\"user\",\"content\":\"" + escapeJson(prompt) + "\"}"
                    + "],"
                    + "\"temperature\":0.5"
                    + "}";
        }

        HttpURLConnection conn = null;
        try {
            URL url = new URL(apiUrl);
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("POST");
            conn.setConnectTimeout(10000);
            conn.setReadTimeout(25000);
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8");

            if (isAnthropic) {
                conn.setRequestProperty("x-api-key", apiKey);
                conn.setRequestProperty("anthropic-version", "2023-06-01");
            } else {
                conn.setRequestProperty("Authorization", "Bearer " + apiKey);
            }

            try (OutputStream os = conn.getOutputStream()) {
                byte[] input = jsonBody.getBytes(StandardCharsets.UTF_8);
                os.write(input, 0, input.length);
            }

            int status = conn.getResponseCode();
            InputStream stream = (status >= 200 && status < 300) ? conn.getInputStream() : conn.getErrorStream();
            String responseText = readStream(stream);

            if (status < 200 || status >= 300) {
                throw new AIServiceException("AI API returned HTTP status " + status + ": " + responseText);
            }

            String content = isAnthropic
                    ? extractJsonStringField(responseText, "\"text\"")
                    : extractJsonStringField(responseText, "\"content\"");

            // Fallback in case an Anthropic-compatible proxy returns OpenAI-style "content"
            if ((content == null || content.isEmpty()) && isAnthropic) {
                content = extractJsonStringField(responseText, "\"content\"");
            }

            if (content == null || content.isEmpty()) {
                throw new AIServiceException("Could not parse assistant content from AI response.");
            }

            logInteraction(prompt, content);
            return content;

        } catch (IOException e) {
            throw new AIServiceException("Network error contacting AI service: " + e.getMessage(), e);
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }

    private static String readStream(InputStream stream) throws IOException {
        if (stream == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        try (Scanner sc = new Scanner(stream, "UTF-8")) {
            while (sc.hasNextLine()) {
                sb.append(sc.nextLine());
            }
        }
        return sb.toString();
    }

    /**
     * Escapes special characters for building a valid JSON string literal manually.
     */
    private static String escapeJson(String text) {
        if (text == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '\\') {
                sb.append("\\\\");
            } else if (c == '"') {
                sb.append("\\\"");
            } else if (c == '\n') {
                sb.append("\\n");
            } else if (c == '\r') {
                sb.append("\\r");
            } else if (c == '\t') {
                sb.append("\\t");
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    /**
     * Extracts a JSON string field value (e.g. "text" for Anthropic or "content" for OpenAI)
     * using ONLY String.indexOf() and String.substring(), handling escaped \" and \n.
     */
    private static String extractJsonStringField(String json, String fieldKey) {
        if (json == null || json.isEmpty()) {
            return null;
        }
        int searchFrom = 0;
        while (searchFrom < json.length()) {
            int keyIndex = json.indexOf(fieldKey, searchFrom);
            if (keyIndex == -1) {
                return null;
            }
            int colonIndex = json.indexOf(':', keyIndex + fieldKey.length());
            if (colonIndex == -1) {
                return null;
            }
            // Skip whitespace after ':'
            int j = colonIndex + 1;
            while (j < json.length() && Character.isWhitespace(json.charAt(j))) {
                j++;
            }
            if (j >= json.length() || json.charAt(j) != '"') {
                // Value is not a string (e.g. "content": [...]), continue searching
                searchFrom = colonIndex + 1;
                continue;
            }

            StringBuilder result = new StringBuilder();
            int i = j + 1;
            while (i < json.length()) {
                char c = json.charAt(i);
                if (c == '\\' && i + 1 < json.length()) {
                    char next = json.charAt(i + 1);
                    if (next == '"') {
                        result.append('"');
                        i += 2;
                        continue;
                    } else if (next == 'n') {
                        result.append('\n');
                        i += 2;
                        continue;
                    } else if (next == 'r') {
                        result.append('\r');
                        i += 2;
                        continue;
                    } else if (next == 't') {
                        result.append('\t');
                        i += 2;
                        continue;
                    } else if (next == '\\') {
                        result.append('\\');
                        i += 2;
                        continue;
                    }
                } else if (c == '"') {
                    break;
                }
                result.append(c);
                i++;
            }
            return result.toString();
        }
        return null;
    }

    /**
     * Appends the prompt, timestamp, and AI response to ai_log.txt.
     */
    public static void logAI(String prompt, String response) {
        logInteraction(prompt, response);
    }

    private static void logInteraction(String prompt, String response) {
        String timestamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
        try (PrintWriter pw = new PrintWriter(new FileOutputStream(LOG_FILE, true))) {
            pw.println("=== AI LOG [" + timestamp + "] ===");
            pw.println("PROMPT:");
            pw.println(prompt);
            pw.println("RESPONSE:");
            pw.println(response);
            pw.println("==========================================");
            pw.println();
        } catch (IOException e) {
            System.out.println("[Warning] Could not write to " + LOG_FILE + ": " + e.getMessage());
        }
    }
}
