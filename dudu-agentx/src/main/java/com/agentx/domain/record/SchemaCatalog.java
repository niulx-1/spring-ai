package com.agentx.domain.record;

import java.util.List;
import java.util.Map;

/**
 * schema 字典的内存模型（由 dudu_agentx.yml 加载）。record 嵌套聚合在一个文件，与 YAML 结构一一对应。
 */
public final class SchemaCatalog {

    private SchemaCatalog() {
    }

    /**
     * YAML 根。
     */
    public record Root(Map<String, TableDesc> tables, Map<String, TableDesc> views,
                       List<GlossaryDesc> glossary) {
        public Map<String, TableDesc> tables() {
            return tables == null ? Map.of() : tables;
        }

        public Map<String, TableDesc> views() {
            return views == null ? Map.of() : views;
        }

        public List<GlossaryDesc> glossary() {
            return glossary == null ? List.of() : glossary;
        }
    }

    /**
     * 表/视图统一形态（视图通常没有 foreignKeys）。
     */
    public record TableDesc(String description,
                            Map<String, ColumnDesc> columns,
                            List<FkDesc> foreignKeys) {
        public Map<String, ColumnDesc> columns() {
            return columns == null ? Map.of() : columns;
        }

        public List<FkDesc> foreignKeys() {
            return foreignKeys == null ? List.of() : foreignKeys;
        }
    }

    /**
     * 字段元信息。nullable 用 Boolean：YAML 可省略，为 null 时默认按可空处理。
     */
    public record ColumnDesc(String type, String comment, Boolean nullable, String key) {
        public boolean isNullable() {
            return nullable == null || nullable;
        }
    }

    /**
     * 外键关系：column → refTable（refColumn）。
     */
    public record FkDesc(String column, String refTable, String refColumn) {
    }

    /**
     * 业务术语标准口径。
     * <p>
     * additive / decomposable / factors / ratio 为归因相关机器字段（可省略），四者含义互不替代：
     * - additive=true 表示可加指标：既能按维度拆，拆完各维度之和也正好等于整体（加法归因）
     * - decomposable=true 表示只能按维度拆、拆完不闭合（如去重类指标「活跃客户」），贡献度仅作方向参考
     * - factors 描述指标的因子分解关系（乘法归因，如 收入 = 交易笔数 × 单笔均价）
     * - ratio 描述比值指标的分子分母（除法归因，如 客单价 = 收入 ÷ 客户数）
     */
    public record GlossaryDesc(String term, String description, String sqlFragment,
                               List<String> synonyms,
                               Boolean additive,
                               Boolean decomposable,
                               List<FactorDesc> factors,
                               RatioDesc ratio) {
        public List<String> synonyms() {
            return synonyms == null ? List.of() : synonyms;
        }

        /**
         * 是否可加指标（可做维度下钻归因，且拆完闭合）；null 视为 false。
         */
        public boolean additiveValue() {
            return Boolean.TRUE.equals(additive);
        }

        /**
         * 是否只能按维度拆、拆完不闭合（去重类指标）；null 视为 false。
         */
        public boolean decomposableValue() {
            return Boolean.TRUE.equals(decomposable);
        }

        public List<FactorDesc> factors() {
            return factors == null ? List.of() : factors;
        }
    }

    /**
     * 指标因子分解项：因子名 + 聚合表达式（乘法归因用）。
     * 例：收入 → [{name=交易笔数, aggExpr=COUNT(p.payment_id)}, {name=单笔均价, aggExpr=SUM(p.amount)/COUNT(p.payment_id)}]
     */
    public record FactorDesc(String name, String aggExpr) {
    }

    /**
     * 比值指标的分子/分母定义（除法归因用）。
     * 例：客单价 → 分子=收入(SUM(p.amount)) ÷ 分母=客户数(COUNT(DISTINCT p.customer_id))
     */
    public record RatioDesc(String numName, String numExpr, String denName, String denExpr) {
    }
}
