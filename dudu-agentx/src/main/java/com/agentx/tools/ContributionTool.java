package com.agentx.tools;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 贡献度计算工具（归因分析的通用原子算子）。
 * <p>
 * 输入一组「维度值/因子的本期值 + 上期值」和指标类型，计算每个对象的贡献度并排序，
 * 输出贡献度排行 + 自校验结果。算法对齐阿里 ICBU 象数的异动归因：
 * <ul>
 *   <li>加法型（可加指标，如收入按部门拆）：贡献 = (本期 - 上期) / 上期总值</li>
 *   <li>乘法型（链路指标，如收入 = 交易笔数 × 单笔均价）：贡献 = LMDI 对数分解，
 *       因子贡献 = 对数平均权重 × ln(本期因子 / 上期因子)</li>
 *   <li>除法型（比值指标，如客单价 = 收入 ÷ 客户数）：结构分解（对称 shift-share），
 *       波动贡献 = (比率变化) × 平均权重，结构贡献 = (权重变化) × 平均比率</li>
 * </ul>
 * <p>
 * 本工具只做「算贡献度」这一件事，不查库、不知道业务分解关系。
 * 分解关系（收入 = 交易笔数 × 单笔均价）由大模型从 glossary 的 factors / ratio 字段获得，
 * 数据由大模型用 executeSql 查好后传入。
 * <p>
 * LMDI 的完美分解性质（各因子贡献之和 = 总变化）作为自校验：若校验偏差超阈值，返回告警。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ContributionTool {

    /**
     * 单次计算最多处理的对象数。
     */
    private static final int MAX_POINTS = 100;

    /**
     * 自校验的允许偏差（乘法型 LMDI 与除法型结构分解共用，按总变化的比例）。
     */
    private static final double CHECK_TOLERANCE = 0.001;

    private final ObjectMapper objectMapper;

    /**
     * 单个贡献对象：label 名称 + 本期值 + 上期值。
     */
    private record DataPoint(String label, double cur, double prev) {
    }

    /**
     * 除法型数据点：label + 分子两期值 + 分母两期值。
     */
    private record RatioPoint(String label, double curNum, double prevNum, double curDen, double prevDen) {
    }

    /**
     * 单个贡献结果：label + 变化量 + 贡献度（绝对）+ 占比。
     */
    private record Contribution(String label, double delta, double amount, double ratio) {
    }

    @Tool(name = "contribution",
            description = "贡献度计算工具（归因分析用）。输入一组「维度值/因子的本期值+上期值」和指标类型，" +
                    "计算每个对象的贡献度并排序，返回贡献度排行与自校验结果，用于定位指标变化的主因。" +
                    "使用时机：归因分析时，先用 executeSql 查出两期数据，再调本工具算贡献度。" +
                    "参数说明：type 为指标类型，additive=加法型（可加指标按维度拆，如收入按部门），" +
                    "multiplicative=乘法型（链路指标按因子拆，如收入=交易笔数×单笔均价），" +
                    "ratio=除法型（比值指标按维度拆，如客单价=收入÷客户数）；" +
                    "additive/multiplicative 的 dataJson 每项 {\"label\":名称,\"cur\":本期值,\"prev\":上期值}，" +
                    "ratio 的 dataJson 每项 {\"label\":名称,\"curNum\":分子本期,\"prevNum\":分子上期,\"curDen\":分母本期,\"prevDen\":分母上期}。" +
                    "本工具只算贡献度，不查数据、不知道分解关系；请用 executeSql 查好两期数据后传入。" +
                    "输出中的自校验只核对所传这批数据的加总关系，不判断数据是否查全：只传 TopN 时以批内合计为基数，" +
                    "校验照样通过，但结论只反映批内。")
    public String contribution(
            @ToolParam(description = "指标类型：additive（加法型，可加指标按维度拆）、multiplicative（乘法型，链路指标按因子拆）或 ratio（除法型，比值指标按维度拆）")
            String type,
            @ToolParam(description = "JSON 数组。additive/multiplicative 每项 {\"label\":\"名称\",\"cur\":本期值,\"prev\":上期值}；ratio 每项 {\"label\":\"名称\",\"curNum\":分子本期,\"prevNum\":分子上期,\"curDen\":分母本期,\"prevDen\":分母上期}")
            String dataJson) {

        if (StringUtils.isBlank(type) || StringUtils.isBlank(dataJson)) {
            return "❌ 参数不能为空。type 取 additive / multiplicative / ratio，dataJson 为 JSON 数组。";
        }

        String t = type.trim().toLowerCase(Locale.ROOT);

        // 除法型数据点结构不同（分子/分母），先分流解析
        if ("ratio".equals(t)) {
            List<RatioPoint> ratioPoints;
            try {
                ratioPoints = parseRatioPoints(dataJson);
            } catch (Exception e) {
                return "❌ dataJson 解析失败：" + e.getMessage()
                        + "\n正确格式（ratio）：[{\"label\":\"华东\",\"curNum\":5.0,\"prevNum\":6.0,\"curDen\":100,\"prevDen\":110}]";
            }
            if (ratioPoints.isEmpty()) {
                return "❌ dataJson 为空数组，请提供至少一个 {label, curNum, prevNum, curDen, prevDen} 对象。";
            }
            if (ratioPoints.size() > MAX_POINTS) {
                return "❌ 对象数量超过上限 " + MAX_POINTS + "。请先按维度聚合，或只传 Top-N 对象。";
            }
            try {
                return ratio(ratioPoints);
            } catch (Exception e) {
                return "❌ 计算失败：" + e.getMessage();
            }
        }

        List<DataPoint> points;
        try {
            points = parsePoints(dataJson);
        } catch (Exception e) {
            return "❌ dataJson 解析失败：" + e.getMessage()
                    + "\n正确格式：[{\"label\":\"华东\",\"cur\":5.0,\"prev\":6.6},{\"label\":\"华南\",\"cur\":3.2,\"prev\":3.5}]";
        }
        if (points.isEmpty()) {
            return "❌ dataJson 为空数组，请提供至少一个 {label, cur, prev} 对象。";
        }
        if (points.size() > MAX_POINTS) {
            return "❌ 对象数量超过上限 " + MAX_POINTS + "。请先按维度聚合，或只传 Top-N 对象"
                    + "（注意：传 Top-N 截断数据时，工具会把这批对象的合计当作基数，"
                    + "算出的贡献度只反映批内相对关系，自校验依旧闭合，不能据此判断数据是否完整）。";
        }

        try {
            return switch (t) {
                case "additive" -> additive(points);
                case "multiplicative" -> multiplicative(points);
                default ->
                        "❌ 不支持的 type：" + type + "。仅支持 additive（加法型）、multiplicative（乘法型）或 ratio（除法型）。";
            };
        } catch (Exception e) {
            return "❌ 计算失败：" + e.getMessage();
        }
    }

    // ── 加法型：贡献 = (本期 - 上期) / 上期总值 ──

    private String additive(List<DataPoint> points) {
        double prevTotal = points.stream().mapToDouble(DataPoint::prev).sum();
        double totalDelta = points.stream().mapToDouble(p -> p.cur - p.prev).sum();
        double deltaPct = prevTotal == 0 ? 0 : totalDelta / prevTotal * 100;
        // 总变化极小时，占比 = 变化/总变化 会爆炸（如 ±10000%），统一按无意义处理
        boolean tinyDelta = Math.abs(totalDelta) < 1e-9 * Math.max(1.0, Math.abs(prevTotal));

        List<Contribution> list = new ArrayList<>(points.size());
        for (DataPoint p : points) {
            double delta = p.cur - p.prev;
            double amount = prevTotal == 0 ? 0 : delta / prevTotal;   // 阿风口径：贡献 = 变化 / 上期总值
            double ratio = tinyDelta ? 0 : delta / totalDelta;        // 占比：变化 / 总变化
            list.add(new Contribution(p.label, delta, amount, ratio));
        }
        list.sort(byAbsDeltaDesc());

        StringBuilder sb = new StringBuilder();
        sb.append("## 贡献度计算（加法型）\n\n");
        sb.append("- 上期总值：").append(fmt(prevTotal))
                .append("，总变化：").append(fmt(totalDelta))
                .append("（").append(fmtPct(deltaPct)).append("）\n\n");
        if (tinyDelta) {
            sb.append("⚠ 总变化接近 0，各对象的占比无意义，已置 0。请直接看变化量列。\n\n");
        }
        sb.append("| 排名 | 对象 | 变化量 | 贡献度(变化/上期总值) | 占比 |\n");
        sb.append("|---|---|---|---|---|\n");
        for (int i = 0; i < list.size(); i++) {
            Contribution c = list.get(i);
            sb.append("| ").append(i + 1).append(" | ").append(c.label())
                    .append(" | ").append(fmt(c.delta()))
                    .append(" | ").append(fmtPct(c.amount() * 100))
                    .append(" | ").append(fmtPct(c.ratio() * 100)).append(" |\n");
        }
        sb.append('\n');
        // 自校验：加法型 Σdelta = totalDelta 数学恒等，仅验证贡献度之和 ≈ 环比变化率
        double amountSum = list.stream().mapToDouble(Contribution::amount).sum();
        sb.append("自校验：贡献度之和 = ").append(fmtPct(amountSum * 100))
                .append("，环比变化率 = ").append(fmtPct(deltaPct))
                .append("（两者应一致，恒等成立）\n");
        return sb.toString().trim();
    }

    // ── 乘法型：LMDI 对数分解 ──

    private String multiplicative(List<DataPoint> points) {
        // 因子值必须 > 0 才能取对数
        for (DataPoint p : points) {
            if (p.cur <= 0 || p.prev <= 0) {
                return "❌ 乘法型要求所有因子的本期值/上期值都 > 0（需取对数）。"
                        + "出现非正值：" + p.label() + " cur=" + p.cur() + " prev=" + p.prev()
                        + "。请检查数据，或改用加法型。";
            }
        }

        double vT = points.stream().mapToDouble(DataPoint::cur).reduce(1, (a, b) -> a * b);
        double v0 = points.stream().mapToDouble(DataPoint::prev).reduce(1, (a, b) -> a * b);
        double totalDelta = vT - v0;

        if (Math.abs(totalDelta) < 1e-12) {
            return "⚠ 总变化为 0（本期乘积 = 上期乘积 = " + fmt(vT) + "）。注意：各因子可能变化相互抵消"
                    + "（如笔数 +10% 而均价 −9.1%），此时 LMDI 权重不稳定，无法给出可靠的因子贡献额；"
                    + "若需分析相互抵消情形，请分别报告各因子的变化率。";
        }

        // 对数平均权重 L(a,b) = (a-b)/(ln a - ln b)
        double L = totalDelta / (Math.log(vT) - Math.log(v0));

        List<Contribution> list = new ArrayList<>(points.size());
        for (DataPoint p : points) {
            double amount = L * Math.log(p.cur / p.prev);   // LMDI 因子贡献
            double ratio = totalDelta == 0 ? 0 : amount / totalDelta;
            double deltaPct = (p.cur / p.prev - 1) * 100;   // 因子变化率（%）
            list.add(new Contribution(p.label, deltaPct, amount, ratio));
        }
        list.sort(byAbsDeltaDesc());

        StringBuilder sb = new StringBuilder();
        sb.append("## 贡献度计算（乘法型，LMDI 对数分解）\n\n");
        sb.append("- 指标本期值 = ").append(fmt(vT)).append("，上期值 = ").append(fmt(v0))
                .append("，总变化 = ").append(fmt(totalDelta)).append("\n\n");
        sb.append("| 排名 | 因子 | 因子变化率 | 贡献额(LMDI) | 占比 |\n");
        sb.append("|---|---|---|---|---|\n");
        for (int i = 0; i < list.size(); i++) {
            Contribution c = list.get(i);
            sb.append("| ").append(i + 1).append(" | ").append(c.label())
                    .append(" | ").append(fmtPct(c.delta()))
                    .append(" | ").append(fmt(c.amount()))
                    .append(" | ").append(fmtPct(c.ratio() * 100)).append(" |\n");
        }
        sb.append('\n');
        // 自校验：LMDI 完美分解，Σ贡献额 应 = 总变化
        double amountSum = list.stream().mapToDouble(Contribution::amount).sum();
        boolean ok = Math.abs(amountSum - totalDelta) <= Math.abs(totalDelta) * CHECK_TOLERANCE;
        sb.append("自校验：贡献额之和 = ").append(fmt(amountSum))
                .append("，总变化 = ").append(fmt(totalDelta))
                .append(ok ? "（✅ 一致，LMDI 完美分解）" : "（❌ 偏差超出容差，结果不可信，请重新传数据）")
                .append('\n');
        return sb.toString().trim();
    }

    // ── 除法型：结构分解（对称 shift-share，交叉项均分）──

    private String ratio(List<RatioPoint> points) {
        double curDenTotal = points.stream().mapToDouble(RatioPoint::curDen).sum();
        double prevDenTotal = points.stream().mapToDouble(RatioPoint::prevDen).sum();
        if (curDenTotal <= 0 || prevDenTotal <= 0) {
            return "❌ 除法型要求分母合计 > 0，当前本期分母合计 = " + fmt(curDenTotal)
                    + "，上期分母合计 = " + fmt(prevDenTotal) + "。请检查数据。";
        }

        double curRate = points.stream().mapToDouble(RatioPoint::curNum).sum() / curDenTotal;
        double prevRate = points.stream().mapToDouble(RatioPoint::prevNum).sum() / prevDenTotal;
        double totalDelta = curRate - prevRate;

        // 单维度分母必须 > 0，否则该维度比率/权重为 NaN，会毒化整个分解
        for (RatioPoint p : points) {
            if (p.curDen <= 0 || p.prevDen <= 0) {
                return "❌ 除法型要求每个维度的分母（本期/上期）都 > 0。维度「" + p.label()
                        + "」分母为 0（curDen=" + fmt(p.curDen()) + "，prevDen=" + fmt(p.prevDen()) + "），"
                        + "其比率与权重无法计算。建议剔除该维度，或合并进「其他」桶后重算。";
            }
        }

        if (Math.abs(totalDelta) < 1e-12) {
            return "⚠ 总变化为 0（本期比率 = 上期比率 = " + fmt(curRate) + "），无需归因。";
        }

        List<Contribution> rateList = new ArrayList<>(points.size());
        List<Contribution> structList = new ArrayList<>(points.size());
        for (RatioPoint p : points) {
            double r = p.curNum / p.curDen;
            double r0 = p.prevNum / p.prevDen;
            double w = p.curDen / curDenTotal;
            double w0 = p.prevDen / prevDenTotal;

            double rateContrib = (r - r0) * (w0 + w) / 2;      // 波动贡献（比率变化 × 平均权重）
            double structContrib = (w - w0) * (r0 + r) / 2;    // 结构贡献（权重变化 × 平均比率）

            rateList.add(new Contribution(p.label, r - r0, rateContrib, rateContrib / totalDelta));
            structList.add(new Contribution(p.label, w - w0, structContrib, structContrib / totalDelta));
        }
        rateList.sort(byAbsDeltaDesc());
        structList.sort(byAbsDeltaDesc());

        double rateSum = rateList.stream().mapToDouble(Contribution::amount).sum();
        double structSum = structList.stream().mapToDouble(Contribution::amount).sum();
        boolean ok = Math.abs(rateSum + structSum - totalDelta) <= Math.abs(totalDelta) * CHECK_TOLERANCE;

        StringBuilder sb = new StringBuilder();
        sb.append("## 贡献度计算（除法型，结构分解）\n\n");
        sb.append("- 指标（比率）本期值 = ").append(fmt(curRate)).append("，上期值 = ").append(fmt(prevRate))
                .append("，总变化 = ").append(fmt(totalDelta)).append("\n\n");

        sb.append("### 波动贡献（各维度自身比率变化）\n\n");
        sb.append("| 排名 | 维度 | 比率变化 | 波动贡献 | 占比 |\n");
        sb.append("|---|---|---|---|---|\n");
        for (int i = 0; i < rateList.size(); i++) {
            Contribution c = rateList.get(i);
            sb.append("| ").append(i + 1).append(" | ").append(c.label())
                    .append(" | ").append(fmt(c.delta()))
                    .append(" | ").append(fmt(c.amount()))
                    .append(" | ").append(fmtPct(c.ratio() * 100)).append(" |\n");
        }

        sb.append("\n### 结构贡献（各维度占比变化）\n\n");
        sb.append("| 排名 | 维度 | 占比变化 | 结构贡献 | 占比 |\n");
        sb.append("|---|---|---|---|---|\n");
        for (int i = 0; i < structList.size(); i++) {
            Contribution c = structList.get(i);
            sb.append("| ").append(i + 1).append(" | ").append(c.label())
                    .append(" | ").append(fmt(c.delta()))
                    .append(" | ").append(fmt(c.amount()))
                    .append(" | ").append(fmtPct(c.ratio() * 100)).append(" |\n");
        }

        sb.append("\n### 汇总\n\n");
        sb.append("- 波动贡献合计：").append(fmt(rateSum))
                .append("（占 ").append(fmtPct(rateSum / totalDelta * 100)).append("）\n");
        sb.append("- 结构贡献合计：").append(fmt(structSum))
                .append("（占 ").append(fmtPct(structSum / totalDelta * 100)).append("）\n");
        sb.append("自校验：波动 + 结构 = ").append(fmt(rateSum + structSum))
                .append("，总变化 = ").append(fmt(totalDelta))
                .append(ok ? "（✅ 一致，对称分解恒等）" : "（❌ 偏差超出容差，结果不可信，请重新传数据）")
                .append('\n');
        return sb.toString().trim();
    }

    // ── 解析与排序 ──

    private List<RatioPoint> parseRatioPoints(String json) throws Exception {
        List<Map<String, Object>> raw = objectMapper.readValue(json, new TypeReference<>() {
        });
        List<RatioPoint> points = new ArrayList<>(raw.size());
        for (Map<String, Object> item : raw) {
            String label = String.valueOf(item.getOrDefault("label", ""));
            Double curNum = toDouble(item.get("curNum"));
            Double prevNum = toDouble(item.get("prevNum"));
            Double curDen = toDouble(item.get("curDen"));
            Double prevDen = toDouble(item.get("prevDen"));
            if (curNum == null || prevNum == null || curDen == null || prevDen == null) {
                throw new IllegalArgumentException(
                        "对象 " + label + " 的 curNum/prevNum/curDen/prevDen 不是数字：" + item);
            }
            points.add(new RatioPoint(label, curNum, prevNum, curDen, prevDen));
        }
        return points;
    }

    private List<DataPoint> parsePoints(String json) throws Exception {
        List<Map<String, Object>> raw = objectMapper.readValue(json, new TypeReference<>() {
        });
        List<DataPoint> points = new ArrayList<>(raw.size());
        for (Map<String, Object> item : raw) {
            String label = String.valueOf(item.getOrDefault("label", ""));
            Double cur = toDouble(item.get("cur"));
            Double prev = toDouble(item.get("prev"));
            if (cur == null || prev == null) {
                throw new IllegalArgumentException(
                        "对象 " + label + " 的 cur/prev 不是数字：" + item);
            }
            points.add(new DataPoint(label, cur, prev));
        }
        return points;
    }

    private static Double toDouble(Object v) {
        if (v == null) {
            return null;
        }
        if (v instanceof Number n) {
            return n.doubleValue();
        }
        if (v instanceof String s) {
            try {
                return Double.parseDouble(s.trim());
            } catch (NumberFormatException e) {
                return null;
            }
        }
        return null;
    }

    /**
     * 按贡献额绝对值降序（贡献大的排前面）。
     */
    private static Comparator<Contribution> byAbsDeltaDesc() {
        return Comparator.comparingDouble((Contribution c) -> -Math.abs(c.amount()))
                .thenComparing(Contribution::label);
    }

    // ── 格式化 ──

    private static String fmt(double v) {
        return BigDecimal.valueOf(v).setScale(4, RoundingMode.HALF_UP)
                .stripTrailingZeros().toPlainString();
    }

    private static String fmtPct(double v) {
        return String.format(Locale.ROOT, "%.2f%%", v);
    }
}
