package com.spring.agentscope2.demo;


import io.agentscope.core.ReActAgent;
import io.agentscope.core.event.TextBlockDeltaEvent;
import io.agentscope.core.message.UserMessage;
import io.agentscope.core.model.Model;
import io.agentscope.core.tool.Toolkit;
import io.agentscope.extensions.model.openai.OpenAIChatModel;
import io.agentscope.extensions.model.openai.formatter.OpenAIChatFormatter;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * 应用层 RAG：检索 → 拼提示 → 普通 ReActAgent。
 * 检索器这里是内存关键词实现（零外部依赖，可直接跑）；生产中替换为
 * 向量库调用即可，prompt 拼装与 agent 调用方式不变。
 */
public class ApplicationLayerRagDemo {

    private record KnowledgeDocument(String id, String content) {
    }

    private static final List<KnowledgeDocument> DOCUMENTS =
            List.of(
                    new KnowledgeDocument(
                            "refund-policy",
                            "Refunds are available within 30 days of purchase. "
                                    + "Annual subscriptions are refunded prorated."),
                    new KnowledgeDocument(
                            "support-hours",
                            "Customer support is available Monday through Friday, "
                                    + "09:00 to 18:00 China Standard Time."),
                    new KnowledgeDocument(
                            "security",
                            "Production data is encrypted in transit and at rest. "
                                    + "Support staff never request account passwords."));

    public static void main(String[] args) {
        String question = "I bought an annual subscription 10 days ago. Can I receive a refund?";

        // ① 应用层检索：这里用关键词，生产换成 embedding + 向量库
        KeywordRetriever retriever = new KeywordRetriever(DOCUMENTS);
        List<KnowledgeDocument> matches = retriever.retrieve(question, 2);
        System.out.println("Question: " + question);
        System.out.println(
                "Retrieved: " + matches.stream().map(KnowledgeDocument::id).toList());
        System.out.println("\nAnswer: ");

        Model model = OpenAIChatModel.builder()
                .apiKey("sk-opay-cETaCDjSZsQd~RwOtMZiiNjJh2fvPm~u65I58i9BmqGgpLTiNiMfBNI0w9$m3An1")
                .baseUrl("https://routers.opays.ai/api/v0/llm/")
                .stream(true)
                .formatter(new OpenAIChatFormatter())
                .modelName("glm-5.4").build();


        // ③ 普通 Agent——没有任何 RAG 配置
        ReActAgent agent =
                ReActAgent.builder()
                        .name("SupportAssistant")
                        .sysPrompt(
                                "You are a customer-support assistant. Answer only with the "
                                        + "retrieved context. If it does not contain the "
                                        + "answer, say that you do not know.")
                        .model(model)
                        .toolkit(new Toolkit())
                        .build();

        // ② 把检索结果拼进 prompt，随消息一起发给 agent
        agent.streamEvents(new UserMessage(buildRagPrompt(question, matches)))
                .doOnNext(
                        event -> {
                            if (event instanceof TextBlockDeltaEvent textDelta) {
                                System.out.print(textDelta.getDelta());
                            }
                        })
                // ⚠️ .blockLast() 仅因这里是 main() 方法才允许；业务代码请保持响应式
                .blockLast();
        System.out.println();
    }

    /**
     * ② 检索结果 → 带上下文的 prompt。
     */
    private static String buildRagPrompt(
            String question, List<KnowledgeDocument> matches) {
        String context =
                matches.isEmpty()
                        ? "(No relevant documents were retrieved.)"
                        : matches.stream()
                        .map(d -> "[" + d.id() + "]\n" + d.content())
                        .collect(Collectors.joining("\n\n"));
        return """
                Retrieved context:
                %s
                
                User question:
                %s
                """
                .formatted(context, question);
    }


    /**
     * ① 极简应用侧检索器：小写分词 + 词元命中计数。
     */
    private static final class KeywordRetriever {
        private static final Pattern TOKEN_SPLITTER = Pattern.compile("[^a-z0-9]+");

        private final List<KnowledgeDocument> documents;

        private KeywordRetriever(List<KnowledgeDocument> documents) {
            this.documents = List.copyOf(documents);
        }

        private List<KnowledgeDocument> retrieve(String query, int limit) {
            Set<String> queryTerms = terms(query);
            return documents.stream()
                    .map(d -> Map.entry(d, score(queryTerms, d.content())))
                    .filter(e -> e.getValue() > 0)
                    .sorted(
                            Map.Entry.<KnowledgeDocument, Integer>comparingByValue(
                                            Comparator.reverseOrder())
                                    .thenComparing(e -> e.getKey().id()))
                    .limit(limit)
                    .map(Map.Entry::getKey)
                    .toList();
        }

        private static int score(Set<String> queryTerms, String document) {
            Set<String> documentTerms = terms(document);
            return (int) queryTerms.stream().filter(documentTerms::contains).count();
        }

        private static Set<String> terms(String text) {
            return TOKEN_SPLITTER
                    .splitAsStream(text.toLowerCase(Locale.ROOT))
                    .filter(term -> term.length() > 2)
                    .collect(Collectors.toUnmodifiableSet());
        }
    }
}
