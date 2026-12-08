package com.spring.agentscope.hook;

import io.agentscope.core.hook.Hook;
import io.agentscope.core.hook.HookEvent;
import io.agentscope.core.hook.PostCallEvent;
import io.agentscope.core.hook.PreCallEvent;
import io.agentscope.core.message.Msg;
import io.agentscope.core.message.MsgRole;
import io.agentscope.core.message.TextBlock;
import reactor.core.publisher.Mono;

import java.util.ArrayList;
import java.util.List;

public class LoggingHook implements Hook {

    @Override
    public <T extends HookEvent> Mono<T> onEvent(T event) {
        return switch (event) {
            case PreCallEvent e -> {
                System.out.println("[Hook] Agent " + e.getAgent().getName() + " starting...");
                List<Msg> inputMessages = new ArrayList<>();
                inputMessages.add(Msg.builder()
                        .role(MsgRole.USER)
                        .content(TextBlock.builder().text("你好，你认为我现在最大的烦恼是什么？").build())
                        .build());
                e.setInputMessages(inputMessages);
                yield Mono.just(event);
            }
            case PostCallEvent e -> {
                System.out.println("[Hook] Agent " + e.getAgent().getName() + " finished.");
                yield Mono.just(event);
            }
            default -> Mono.just(event);  // 其他事件直接透传
        };
    }
}