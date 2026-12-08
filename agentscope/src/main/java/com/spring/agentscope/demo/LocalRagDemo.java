package com.spring.agentscope.demo;

import io.agentscope.core.ReActAgent;
import io.agentscope.core.embedding.EmbeddingModel;
import io.agentscope.core.embedding.openai.OpenAITextEmbedding;
import io.agentscope.core.message.Msg;
import io.agentscope.core.message.MsgRole;
import io.agentscope.core.message.TextBlock;
import io.agentscope.core.model.OpenAIChatModel;
import io.agentscope.core.rag.RAGMode;
import io.agentscope.core.rag.knowledge.SimpleKnowledge;
import io.agentscope.core.rag.model.Document;
import io.agentscope.core.rag.reader.PDFReader;
import io.agentscope.core.rag.reader.ReaderInput;
import io.agentscope.core.rag.store.InMemoryStore;

import java.io.IOException;
import java.util.List;

public class LocalRagDemo {
    public static void main(String[] args) throws IOException {
        String apiKey = "sk-opay-cETaCDjSZsQd~RwOtMZiiNjJh2fvPm~u65I58i9BmqGgpLTiNiMfBNI0w9$m3An1";

        // 1. 起 Embedding + 内存向量库
        EmbeddingModel embed = OpenAITextEmbedding.builder()
                .baseUrl("https://routers.opays.ai/api/v0/llm/")
                .apiKey(apiKey).modelName("jina-embeddings-v3").dimensions(1024).build();
        InMemoryStore store = InMemoryStore.builder().dimensions(1024).build();
        SimpleKnowledge knowledge = SimpleKnowledge.builder()
                .embeddingModel(embed).embeddingStore(store).build();

        // 2. 灌数据（PDF）
        PDFReader reader = new PDFReader();
        List<Document> docs = reader.read(ReaderInput.fromPath("/Users/niulx/Desktop/TB账号合并专属操作指南1201.pdf")).block();
        knowledge.addDocuments(docs).block();

        // 3. 起 Agent，自动注入
        ReActAgent agent = ReActAgent.builder()
                .name("FAQBot")
                .sysPrompt("基于检索到的知识回答用户问题；若没找到请明确告知。")
                .model(OpenAIChatModel.builder()
                        .apiKey(apiKey)
                        .baseUrl("https://routers.opays.ai/api/v0/llm/")
                        .modelName("glm-5.4")
                        .build())
                .knowledge(knowledge)
                .ragMode(RAGMode.GENERIC)     // 关键：自动 Hook
                .build();

        Msg msg = Msg.builder()
                .role(MsgRole.USER)
                .content(TextBlock.builder().text("账号合并的原因是啥？").build())
                .build();
        System.out.println(agent.call(msg).block().getTextContent());
    }
}
