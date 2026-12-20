package com.paolopr11.openredirex;

import android.app.Activity;
import android.graphics.Color;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final JSONArray conversation = new JSONArray();
    private EditText endpointInput;
    private EditText modelInput;
    private EditText messageInput;
    private Button sendButton;
    private Button clearButton;
    private LinearLayout messagesLayout;
    private ScrollView messagesScroll;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        buildInterface();
        addMessage("Sistema", "Conecte-se ao Ollama local e converse com seu modelo.");
    }

    private void buildInterface() {
        int spacing = dp(16);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(spacing, spacing, spacing, spacing);
        root.setBackgroundColor(Color.rgb(247, 248, 250));

        TextView title = new TextView(this);
        title.setText("OpenRedirex Assistant");
        title.setTextSize(22);
        title.setTextColor(Color.rgb(26, 43, 68));
        root.addView(title);

        TextView subtitle = new TextView(this);
        subtitle.setText("Chat local com Ollama. O app não executa varreduras.");
        subtitle.setTextSize(14);
        subtitle.setPadding(0, dp(4), 0, spacing);
        root.addView(subtitle);

        endpointInput = addInput(root, "Endereço do Ollama", "http://10.0.2.2:11434");
        modelInput = addInput(root, "Modelo", "gpt-oss:20b");

        messagesScroll = new ScrollView(this);
        messagesLayout = new LinearLayout(this);
        messagesLayout.setOrientation(LinearLayout.VERTICAL);
        messagesLayout.setPadding(dp(10), dp(10), dp(10), dp(10));
        messagesScroll.addView(messagesLayout);
        LinearLayout.LayoutParams messageParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f);
        messageParams.topMargin = dp(12);
        root.addView(messagesScroll, messageParams);

        messageInput = addInput(root, "Mensagem", "");
        messageInput.setSingleLine(false);
        messageInput.setMinLines(2);
        messageInput.setMaxLines(4);
        messageInput.setInputType(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        messageInput.setGravity(Gravity.TOP | Gravity.START);

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setPadding(0, dp(8), 0, 0);
        sendButton = new Button(this);
        sendButton.setText("Enviar");
        actions.addView(sendButton, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        clearButton = new Button(this);
        clearButton.setText("Limpar conversa");
        actions.addView(clearButton, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        root.addView(actions);

        sendButton.setOnClickListener(view -> sendMessage());
        messageInput.setOnEditorActionListener((textView, actionId, event) -> {
            sendMessage();
            return true;
        });
        clearButton.setOnClickListener(view -> {
            synchronized (conversation) {
                conversation.put(new JSONObject()
                        .put("role", "system")
                        .put("content", assistantInstructions()));
            }
            messagesLayout.removeAllViews();
            addMessage("Sistema", "Conversa limpa.");
        });

        setContentView(root);
    }

    private EditText addInput(LinearLayout parent, String hint, String value) {
        EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setHint(hint);
        input.setText(value);
        input.setTextSize(15);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        params.topMargin = dp(6);
        parent.addView(input, params);
        return input;
    }

    private void sendMessage() {
        String text = messageInput.getText().toString().trim();
        String endpoint = endpointInput.getText().toString().trim();
        String model = modelInput.getText().toString().trim();

        if (text.isEmpty()) {
            messageInput.setError("Digite uma mensagem.");
            return;
        }
        if (endpoint.isEmpty() || model.isEmpty()) {
            addMessage("Erro", "Informe o endereço do Ollama e o nome do modelo.");
            return;
        }

        messageInput.setText("");
        sendButton.setEnabled(false);
        clearButton.setEnabled(false);
        addMessage("Você", text);
        addMessage("Sistema", "Aguardando resposta do Ollama...");

        executor.execute(() -> {
            try {
                String answer = requestOllama(endpoint, model, text);
                runOnUiThread(() -> {
                    removeLastMessage();
                    addMessage(model, answer);
                    sendButton.setEnabled(true);
                    clearButton.setEnabled(true);
                });
            } catch (IOException | JSONException error) {
                runOnUiThread(() -> {
                    removeLastMessage();
                    addMessage("Erro", error.getMessage() == null
                            ? "Não foi possível obter resposta do Ollama."
                            : error.getMessage());
                    sendButton.setEnabled(true);
                    clearButton.setEnabled(true);
                });
            }
        });
    }

    private String requestOllama(String endpoint, String model, String userText)
            throws IOException, JSONException {
        HttpURLConnection connection = null;
        try {
            URL url = new URL(endpoint.replaceAll("/+$", "") + "/api/chat");
            connection = (HttpURLConnection) url.openConnection();
            connection.setRequestMethod("POST");
            connection.setConnectTimeout(10_000);
            connection.setReadTimeout(120_000);
            connection.setDoOutput(true);
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");

            synchronized (conversation) {
                if (conversation.length() == 0) {
                    conversation.put(new JSONObject()
                            .put("role", "system")
                            .put("content", assistantInstructions()));
                }
                conversation.put(new JSONObject()
                        .put("role", "user")
                        .put("content", userText));

                JSONObject payload = new JSONObject()
                        .put("model", model)
                        .put("stream", false)
                        .put("messages", new JSONArray(conversation.toString()));
                try (OutputStream output = connection.getOutputStream()) {
                    output.write(payload.toString().getBytes(StandardCharsets.UTF_8));
                }
            }

            int status = connection.getResponseCode();
            InputStream responseStream = status >= 200 && status < 300
                    ? connection.getInputStream() : connection.getErrorStream();
            String response = readFully(responseStream);
            if (status < 200 || status >= 300) {
                throw new IOException("Ollama respondeu HTTP " + status + ": " + response);
            }

            String answer = new JSONObject(response)
                    .getJSONObject("message")
                    .optString("content", "").trim();
            if (answer.isEmpty()) {
                throw new IOException("O Ollama retornou uma resposta vazia.");
            }
            synchronized (conversation) {
                conversation.put(new JSONObject()
                        .put("role", "assistant")
                        .put("content", answer));
            }
            return answer;
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    private String assistantInstructions() {
        return "Você é um assistente de chat no Android. Responda em português quando possível. "
                + "Não execute ações nem faça varreduras de rede; apenas converse com o usuário.";
    }

    private String readFully(InputStream input) throws IOException {
        if (input == null) {
            return "";
        }
        try (InputStream stream = input;
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[4096];
            int read;
            while ((read = stream.read(buffer)) != -1) {
                output.write(buffer, 0, read);
            }
            return output.toString(StandardCharsets.UTF_8.name());
        }
    }

    private void addMessage(String sender, String text) {
        TextView message = new TextView(this);
        message.setText(sender + ": " + text);
        message.setTextSize(15);
        message.setTextColor(Color.rgb(36, 45, 59));
        message.setPadding(dp(10), dp(8), dp(10), dp(8));
        messagesLayout.addView(message);
        messagesScroll.post(() -> messagesScroll.fullScroll(View.FOCUS_DOWN));
    }

    private void removeLastMessage() {
        int count = messagesLayout.getChildCount();
        if (count > 0) {
            messagesLayout.removeViewAt(count - 1);
        }
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    @Override
    protected void onDestroy() {
        executor.shutdownNow();
        super.onDestroy();
    }
}
