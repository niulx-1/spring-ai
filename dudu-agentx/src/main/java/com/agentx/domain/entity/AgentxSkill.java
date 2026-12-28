package com.agentx.domain.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * agentx_skill 表实体。
 */
@Data
@TableName("agentx_skill")
public class AgentxSkill {


    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /**
     * skill 目录名（唯一键）
     */
    @TableField("name")
    private String name;

    /**
     * skill 目录绝对路径
     */
    @TableField("skill_path")
    private String skillPath;

    /**
     * skill 描述（SKILL.md frontmatter 的 description）
     */
    private String description;

    /**
     * 0=禁用 1=启用
     */
    private Integer enabled;

    /**
     * 上传的原始 zip 文件名
     */
    @TableField("file_name")
    private String fileName;

    @TableField("created_at")
    private LocalDateTime createdAt;

    @TableField("updated_at")
    private LocalDateTime updatedAt;
}
