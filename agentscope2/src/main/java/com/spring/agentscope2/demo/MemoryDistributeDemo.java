package com.spring.agentscope2.demo;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import io.agentscope.core.agent.RuntimeContext;
import io.agentscope.core.message.UserMessage;
import io.agentscope.core.model.Model;
import io.agentscope.extensions.jdbc.JdbcDistributedStore;
import io.agentscope.extensions.model.openai.OpenAIChatModel;
import io.agentscope.extensions.model.openai.formatter.OpenAIChatFormatter;
import io.agentscope.extensions.mysql.state.MysqlAgentStateStore;
import io.agentscope.harness.agent.HarnessAgent;
import io.agentscope.harness.agent.filesystem.spec.LocalFilesystemSpec;
import io.agentscope.harness.agent.filesystem.spec.RemoteFilesystemSpec;
import io.agentscope.harness.agent.memory.compaction.ToolResultEvictionConfig;

import javax.sql.DataSource;

public class MemoryDistributeDemo {

    /**
     * 创建连接 MySQL 的 HikariCP 数据源。
     * <p>
     * MysqlAgentStateStore 会自动建库建表（agentscope.agentscope_sessions），
     * 所以连接的账号需要有 CREATE DATABASE / CREATE TABLE 权限。
     */
    private static DataSource createMysqlDataSource() {
        HikariConfig config = new HikariConfig();
        config.setJdbcUrl("jdbc:mysql://localhost:3306/gogo_travel");
        config.setUsername("root");
        config.setDriverClassName("com.mysql.cj.jdbc.Driver");
        config.setMaximumPoolSize(10);
        config.setMinimumIdle(2);
        config.setConnectionTimeout(30_000);
        config.setPoolName("agentscope-mysql-pool");
        return new HikariDataSource(config);
    }

    public static void main(String[] args) {
        Model model = OpenAIChatModel.builder()
                .apiKey("sk-opay-cETaCDjSZsQd~RwOtMZiiNjJh2fvPm~u65I58i9BmqGgpLTiNiMfBNI0w9$m3An1")
                .baseUrl("https://routers.opays.ai/api/v0/llm/")
                .stream(true)
                .formatter(new OpenAIChatFormatter())
                .modelName("glm-5.4").build();

        DataSource dataSource = createMysqlDataSource();
        // 只要配了 workspace + model,默认就启用:两层长期记忆 + 后台维护;
        HarnessAgent agent = HarnessAgent.builder()
                .name("memoryDemo")
                .sysPrompt("You are a assistant.")
                .model(model)
                .stateStore(new MysqlAgentStateStore(dataSource, "gogo_travel", "agentscope_session", true))
                .distributedStore(JdbcDistributedStore.create(dataSource))
                .toolResultEviction(ToolResultEvictionConfig.defaults())
                .filesystem(new RemoteFilesystemSpec())
                .build();

        RuntimeContext ctx = RuntimeContext.builder()
                .sessionId("demo-session1").userId("niulx").build();

        System.out.println(agent.call(new UserMessage("My name is niulx and I'm a software engineer."), ctx).block().getTextContent());

        //新建一个agent，模拟应用重启，或者请求到集群中另外一台机器上。
        agent = HarnessAgent.builder()
                .name("memoryDemo")
                .sysPrompt("You are a assistant.")
                .model(model)
                .stateStore(new MysqlAgentStateStore(dataSource, "gogo_travel", "agentscope_session", false))
                .distributedStore(JdbcDistributedStore.create(dataSource))
                .toolResultEviction(ToolResultEvictionConfig.defaults())
                .filesystem(new RemoteFilesystemSpec())
                .build();

        // 同一 (userId, sessionId):第一轮状态被 AgentStateStore 自动恢复
        System.out.println(agent.call(new UserMessage("我叫什么?我是干啥的?"), ctx).block().getTextContent());
    }
}
