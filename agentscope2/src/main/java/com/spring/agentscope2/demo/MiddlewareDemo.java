package com.spring.agentscope2.demo;

import io.agentscope.core.agent.Agent;
import io.agentscope.core.agent.RuntimeContext;
import io.agentscope.core.event.AgentEvent;
import io.agentscope.core.middleware.AgentInput;
import io.agentscope.core.middleware.MiddlewareBase;
import io.agentscope.core.middleware.ModelCallInput;
import io.agentscope.core.model.Model;
import io.agentscope.extensions.model.openai.OpenAIChatModel;
import io.agentscope.extensions.model.openai.formatter.OpenAIChatFormatter;
import io.agentscope.harness.agent.HarnessAgent;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Function;

public class MiddlewareDemo {

    /**
     * 1) 计时:onModelCall 拿到每次 LLM 调用耗时
     */
    static class Timing implements MiddlewareBase {
        @Override
        public Flux<AgentEvent> onModelCall(Agent a, RuntimeContext ctx, ModelCallInput in,
                                            Function<ModelCallInput, Flux<AgentEvent>> next) {
            long start = System.nanoTime();
            return next.apply(in).doFinally(sig ->
                    System.out.printf("[timing] %s %dms%n",
                            a.getName(), (System.nanoTime() - start) / 1_000_000));
        }
    }

    /**
     * 2) 限速:两次模型调用之间强制最小间隔
     */
    static class RateLimit implements MiddlewareBase {
        private final long minIntervalMs;
        private final AtomicLong lastCall = new AtomicLong(0);

        RateLimit(Duration d) {
            this.minIntervalMs = d.toMillis();
        }

        @Override
        public Flux<AgentEvent> onModelCall(Agent a, RuntimeContext ctx, ModelCallInput in,
                                            Function<ModelCallInput, Flux<AgentEvent>> next) {
            long now = System.currentTimeMillis();
            long wait = minIntervalMs - (now - lastCall.get());
            Mono<Void> delay = wait > 0
                    ? Mono.delay(Duration.ofMillis(wait)).then()
                    : Mono.empty();
            return delay.thenMany(next.apply(in))
                    .doOnSubscribe(s -> lastCall.set(System.currentTimeMillis()));
        }
    }

    /**
     * 3) 动态 system prompt:把当前时间注入
     */
    static class DynamicPrompt implements MiddlewareBase {
        @Override
        public Mono<String> onSystemPrompt(Agent a, RuntimeContext ctx, String current) {
            return Mono.just(current + "\n\n## Now\n" + java.time.Instant.now());
        }
    }

    /**
     * 4) 整个 agent 调用级别的剖析:onAgent 包裹完整 ReAct 循环,一次 call() 只触发一次。
     * <p>"进入"逻辑(next.apply 前)在组装期同步执行;"出来"逻辑(doOnNext/doFinally)
     * 在事件回流、流终止时触发——注意不要把后置逻辑直接写在 next.apply 之后,
     * 那段代码在订阅前就执行完了。
     */
    static class CallProfiler implements MiddlewareBase {
        @Override
        public Flux<AgentEvent> onAgent(Agent a, RuntimeContext ctx, AgentInput in,
                                        Function<AgentInput, Flux<AgentEvent>> next) {
            long start = System.nanoTime();
            AtomicLong eventCount = new AtomicLong(0);
            System.out.printf("[profiler] %s 开始执行, 输入 %d 条消息%n",
                    a.getName(), in.msgs().size());
            return next.apply(in)
                    .doOnNext(e -> eventCount.incrementAndGet())
                    .doFinally(sig -> System.out.printf(
                            "[profiler] %s 执行结束: 事件 %d 个, 总耗时 %dms, 终止信号=%s%n",
                            a.getName(), eventCount.get(),
                            (System.nanoTime() - start) / 1_000_000, sig));
        }
    }

    public static void main(String[] args) {

        Model model = OpenAIChatModel.builder()
                .apiKey("sk-opay-cETaCDjSZsQd~RwOtMZiiNjJh2fvPm~u65I58i9BmqGgpLTiNiMfBNI0w9$m3An1")
                .baseUrl("https://routers.opays.ai/api/v0/llm/")
                .stream(true)
                .formatter(new OpenAIChatFormatter())
                .modelName("glm-5.4").build();

        HarnessAgent agent = HarnessAgent.builder()
                .name("assistant")
                .model(model)
                .middlewares(List.of(
                        new Timing(),
                        new RateLimit(Duration.ofMillis(300)),
                        new DynamicPrompt(),
                        new CallProfiler()))
                .build();

        agent.call("北京现在几点?").block();
    }
}
