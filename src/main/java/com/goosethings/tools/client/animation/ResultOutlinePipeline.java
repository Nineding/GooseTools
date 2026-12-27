package com.goosethings.tools.client.animation;

import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.renderer.BindGroupLayouts;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.minecraft.resources.Identifier;

public final class ResultOutlinePipeline {
    public static final GuiPipeline OUTLINE = GuiPipeline.of(() -> textured()
            .withLocation(Identifier.fromNamespaceAndPath("goosetools", "pipeline/result_outline"))
            .withFragmentShader(Identifier.fromNamespaceAndPath("goosetools", "core/result_outline"))
            .build());

    public static final GuiPipeline DEATH_FADE = GuiPipeline.of(() -> textured()
            .withLocation(Identifier.fromNamespaceAndPath("goosetools", "pipeline/result_death_fade"))
            .withFragmentShader(Identifier.fromNamespaceAndPath("goosetools", "core/result_death_fade"))
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT_PREMULTIPLIED_ALPHA))
            .build());

    public static final GuiPipeline DEATH_FADE_OUTLINE = GuiPipeline.of(() -> textured()
            .withLocation(Identifier.fromNamespaceAndPath("goosetools", "pipeline/result_death_fade_outline"))
            .withFragmentShader(Identifier.fromNamespaceAndPath("goosetools", "core/result_outline"))
            .withShaderDefine("RESULT_DEATH_FADE")
            .build());

    private static RenderPipeline.Builder textured() {
        return RenderPipeline.builder(RenderPipelines.GLOBALS_SNIPPET)
                .withBindGroupLayout(BindGroupLayouts.PROJECTION)
                .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
                .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
                .withVertexShader("core/position_tex_color")
                .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR)
                .withPrimitiveTopology(PrimitiveTopology.QUADS)
                .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT));
    }

    private ResultOutlinePipeline() {}

    public static void bootstrap() {}
}
