package com.agent.entity.record;

import com.agent.enums.PptIntent;

/**
 * 意图识别结果
 */
public record PptIntentResult(PptIntent intent, String reason) {
}
