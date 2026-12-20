package com.y271727uy.FRMC.integration.oculus.flywheel.transformer;

import com.y271727uy.FRMC.integration.oculus.flywheel.IrisFlwCompat;
import com.y271727uy.FRMC.integration.oculus.flywheel.flywheel.RenderLayerEventStateManager;
import io.github.douira.glsl_transformer.GLSLParser;
import io.github.douira.glsl_transformer.GLSLParser.CompoundStatementContext;
import io.github.douira.glsl_transformer.ast.data.ChildNodeList;
import io.github.douira.glsl_transformer.ast.node.TranslationUnit;
import io.github.douira.glsl_transformer.ast.node.Version;
import io.github.douira.glsl_transformer.ast.node.abstract_node.ASTNode;
import io.github.douira.glsl_transformer.ast.node.declaration.DeclarationMember;
import io.github.douira.glsl_transformer.ast.node.declaration.TypeAndInitDeclaration;
import io.github.douira.glsl_transformer.ast.node.expression.Expression;
import io.github.douira.glsl_transformer.ast.node.expression.ReferenceExpression;
import io.github.douira.glsl_transformer.ast.node.expression.binary.AssignmentExpression;
import io.github.douira.glsl_transformer.ast.node.expression.unary.MemberAccessExpression;
import io.github.douira.glsl_transformer.ast.node.external_declaration.DeclarationExternalDeclaration;
import io.github.douira.glsl_transformer.ast.node.external_declaration.ExternalDeclaration;
import io.github.douira.glsl_transformer.ast.node.statement.CompoundStatement;
import io.github.douira.glsl_transformer.ast.node.statement.Statement;
import io.github.douira.glsl_transformer.ast.node.statement.terminal.ExpressionStatement;
import io.github.douira.glsl_transformer.ast.node.type.specifier.BuiltinNumericTypeSpecifier;
import io.github.douira.glsl_transformer.ast.print.ASTPrinter;
import io.github.douira.glsl_transformer.ast.query.Root;
import io.github.douira.glsl_transformer.ast.query.RootSupplier;
import io.github.douira.glsl_transformer.ast.query.index.ExternalDeclarationIndex;
import io.github.douira.glsl_transformer.ast.query.index.IdentifierIndex;
import io.github.douira.glsl_transformer.ast.query.index.SuperclassNodeIndex;
import io.github.douira.glsl_transformer.ast.query.match.AutoHintedMatcher;
import io.github.douira.glsl_transformer.ast.transform.ASTBuilder;
import io.github.douira.glsl_transformer.ast.transform.ASTInjectionPoint;
import io.github.douira.glsl_transformer.ast.transform.JobParameters;
import io.github.douira.glsl_transformer.ast.transform.SingleASTTransformer;
import io.github.douira.glsl_transformer.ast.traversal.ASTBaseVisitor;
import io.github.douira.glsl_transformer.ast.traversal.ASTVisitor;
import io.github.douira.glsl_transformer.parser.ParseShape;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.irisshaders.iris.helpers.StringPair;
import net.irisshaders.iris.shaderpack.preprocessor.JcppProcessor;

public class GlslTransformerVertPatcher {
    private static final String FLW_VERTEX_POS_DECL = "flw_vertexPos";
    private static final String FLW_VERTEX_TEX_COORD = "flw_vertexTexCoord";
    private static final String FLW_VERTEX_COLOR = "flw_vertexColor";
    private static final String FLW_VERTEX_LIGHT = "flw_vertexLight";
    private static final String FLW_VERTEX_NORMAL = "flw_vertexNormal";

    public static final Set<String> TO_REMOVE_ATTRIBUTES = Set.of("at_tangent", "at_midBlock", "mc_Entity", "mc_midTexCoord");
    public static final AutoHintedMatcher<Expression> FTRANSFORM_EXPR = new AutoHintedMatcher<>("ftransform()", ParseShape.EXPRESSION);
    public static final ASTVisitor<Boolean> V_NORMAL_MEMBER_REASSIGN = new ReassignMatcherVisitor("v", "normal");
    public static final ASTVisitor<Boolean> V_TEXCOORDS_MEMBER_REASSIGN = new ReassignMatcherVisitor("v", "texCoords");

    private static final ParseShape<CompoundStatementContext, CompoundStatement> COMPOUND_STATEMENT_SHAPE = new ParseShape<>(
        CompoundStatementContext.class,
        GLSLParser::compoundStatement,
        ASTBuilder::visitCompoundStatement
    );
    private static final Pattern VERSION_PATTERN = Pattern.compile("#version\\s+(\\d+)");

    private final SingleASTTransformer<ContextParameter> transformer = new SingleASTTransformer<>() {
        {
            this.setRootSupplier(RootSupplier.PREFIX_UNORDERED_ED_EXACT);
        }

        @Override
        public TranslationUnit parseTranslationUnit(Root rootInstance, String input) {
            Matcher matcher = VERSION_PATTERN.matcher(input);
            if (!matcher.find()) {
                throw new IllegalArgumentException("No #version directive found in source code!");
            }
            int versionNum = Integer.parseInt(matcher.group(1));
            if (versionNum < 330) {
                versionNum = 330;
                IrisFlwCompat.LOGGER.warn("GLSL version is lower than 330, raising to 330 for Flywheel instancing");
            }
            GlslTransformerVertPatcher.this.transformer.getLexer().version = Version.fromNumber(versionNum);
            return super.parseTranslationUnit(rootInstance, input);
        }
    };

    private final SingleASTTransformer<ContextParameter> flwTransformer;

    public GlslTransformerVertPatcher() {
        this.transformer.setTransformation(this::transform);
        this.flwTransformer = new SingleASTTransformer<>();
        this.flwTransformer.setRootSupplier(new RootSupplier(
            SuperclassNodeIndex::withOrdered,
            IdentifierIndex::withOnlyExact,
            ExternalDeclarationIndex::withOnlyExactOrdered
        ));
        this.flwTransformer.getLexer().version = Version.GLSL33;
    }

    private void transform(TranslationUnit tree, Root root, ContextParameter parameter) {
        String processedFlwSource = JcppProcessor.glslPreprocessSource(
            parameter.flwVertexTemplate,
            List.of(new StringPair("VERTEX_SHADER", "1"))
        );
        parameter.flwTree = this.flwTransformer.parseSeparateTranslationUnit(processedFlwSource);
        ChildNodeList<ExternalDeclaration> predefinesStats = this.processFlywheelPredefine(parameter);
        ChildNodeList<Statement> prependMainStats = this.processFlywheelCreateVertex(parameter);
        tree.injectNodes(ASTInjectionPoint.BEFORE_DECLARATIONS, predefinesStats);
        tree.prependMainFunctionBody(prependMainStats);

        root.replaceReferenceExpressions(
            this.transformer,
            "gl_Vertex",
            String.format("inverse(gl_ProjectionMatrix*gl_ModelViewMatrix)* flw_viewProjection * %s", FLW_VERTEX_POS_DECL)
        );
        root.replaceReferenceExpressions(
            this.transformer,
            "gl_MultiTexCoord0",
            String.format("vec4(%s,0,1)", FLW_VERTEX_TEX_COORD)
        );
        root.replaceReferenceExpressions(this.transformer, "gl_Normal", FLW_VERTEX_NORMAL);
        if (parameter.getUseLightLut()) {
            root.replaceReferenceExpressions(
                this.transformer,
                "gl_Color",
                String.format("%s * vec4(_flw_ao, _flw_ao, _flw_ao, 1)", FLW_VERTEX_COLOR)
            );
        } else {
            root.replaceReferenceExpressions(this.transformer, "gl_Color", FLW_VERTEX_COLOR);
        }

        root.replaceExpressionMatches(this.transformer, FTRANSFORM_EXPR, String.format("flw_viewProjection * %s", FLW_VERTEX_POS_DECL));

        Map<String, Integer> originalAttrVecDims = new HashMap<>();
        removeOriginalAttributes(root, originalAttrVecDims);
        int atTangentDim = originalAttrVecDims.getOrDefault("at_tangent", 4);
        int atMidBlockDim = originalAttrVecDims.getOrDefault("at_midBlock", 4);
        int mcMidTexCoordDim = originalAttrVecDims.getOrDefault("mc_midTexCoord", 4);
        int mcEntityDim = originalAttrVecDims.getOrDefault("mc_Entity", 2);

        if (parameter.isExtendedVertexFormat) {
            this.replaceReferenceExpressionsWithCorrectSwizzle(root, this.transformer, "at_tangent", "_flw_at_tangent", atTangentDim);
            this.replaceReferenceExpressionsWithCorrectSwizzle(root, this.transformer, "mc_Entity", "_flw_mc_Entity", mcEntityDim);
            this.replaceReferenceExpressionsWithCorrectSwizzle(root, this.transformer, "mc_midTexCoord", "_flw_mc_midTexCoord", mcMidTexCoordDim);
            this.replaceReferenceExpressionsWithCorrectSwizzle(root, this.transformer, "at_midBlock", "_flw_at_midBlock", atMidBlockDim);
        } else {
            root.replaceReferenceExpressions(this.transformer, "at_tangent", getSwizzleFromDimension("_flw_fake_tangent", atTangentDim));
            root.replaceReferenceExpressions(this.transformer, "mc_Entity", getZeroFromDimension(mcEntityDim));
            root.replaceReferenceExpressions(this.transformer, "mc_midTexCoord", getZeroFromDimension(mcMidTexCoordDim));
            root.replaceReferenceExpressions(this.transformer, "at_midBlock", getZeroFromDimension(atMidBlockDim));
        }

        if (!RenderLayerEventStateManager.isRenderingShadow()) {
            root.replaceReferenceExpressionsReport(
                this.transformer,
                "gl_MultiTexCoord1",
                String.format("(vec4(%s*256.0,0,1))", FLW_VERTEX_LIGHT)
            );
        }
    }

    private static void removeOriginalAttributes(Root root, Map<String, Integer> attrVectorDims) {
        root.process(
            root.nodeIndex.getStream(DeclarationExternalDeclaration.class).distinct(),
            node -> {
                if (node.getDeclaration() instanceof TypeAndInitDeclaration typeAndInitDeclaration) {
                    Optional<DeclarationMember> foundMember = typeAndInitDeclaration.getMembers()
                        .stream()
                        .filter(member -> TO_REMOVE_ATTRIBUTES.contains(member.getName().getName()))
                        .findAny();
                    if (foundMember.isPresent()) {
                        if (typeAndInitDeclaration.getType().getTypeSpecifier() instanceof BuiltinNumericTypeSpecifier numericTypeSpecifier) {
                            String name = foundMember.get().getName().getName();
                            int[] dimensions = numericTypeSpecifier.type.getDimensions();
                            int dim = dimensions.length > 0 ? dimensions[0] : 1;
                            attrVectorDims.put(name, dim);
                        }
                        node.detachAndDelete();
                    }
                }
            }
        );
    }

    private ChildNodeList<ExternalDeclaration> processFlywheelPredefine(ContextParameter parameter) {
        StringBuilder beforeDeclarationContent = new StringBuilder();
        if (!parameter.isExtendedVertexFormat) {
            beforeDeclarationContent.append("vec4 _flw_fake_tangent;");
        }
        if (parameter.getUseLightLut()) {
            beforeDeclarationContent.append("float _flw_ao;");
        }

        TranslationUnit flwTree = parameter.flwTree;
        if (!beforeDeclarationContent.isEmpty()) {
            ExternalDeclaration additionDeclarations = this.flwTransformer.parseNodeSeparate(
                this.flwTransformer.getRootSupplier(),
                ParseShape.EXTERNAL_DECLARATION,
                beforeDeclarationContent.toString()
            );
            flwTree.injectNode(ASTInjectionPoint.BEFORE_DECLARATIONS, additionDeclarations);
        }

        Root flwPredefineRoot = flwTree.getRoot();
        flwPredefineRoot.process(flwPredefineRoot.nodeIndex.getStream(ExpressionStatement.class), statement -> {
            if (Boolean.TRUE.equals(V_NORMAL_MEMBER_REASSIGN.startVisit(statement))) {
                String assignStatStr = ASTPrinter.printSimple(statement).replace("v.normal", "_flw_at_tangent.xyz");
                CompoundStatement statements = statement.getAncestor(CompoundStatement.class);
                int index = statements.getStatements().indexOf(statement);
                statements.getStatements().add(index + 1, this.flwTransformer.parseStatement(flwPredefineRoot, assignStatStr));
            }
        });
        flwPredefineRoot.process(flwPredefineRoot.nodeIndex.getStream(ExpressionStatement.class), statement -> {
            if (Boolean.TRUE.equals(V_TEXCOORDS_MEMBER_REASSIGN.startVisit(statement))) {
                String assignStatStr = ASTPrinter.printSimple(statement).replace("v.texCoords", "_flw_mc_midTexCoord.xy");
                CompoundStatement statements = statement.getAncestor(CompoundStatement.class);
                int index = statements.getStatements().indexOf(statement);
                statements.getStatements().add(index + 1, this.flwTransformer.parseStatement(flwPredefineRoot, assignStatStr));
            }
        });
        ExternalDeclaration mainFunc = flwTree.getOneMainDefinitionBody().getAncestor(ExternalDeclaration.class);
        return ChildNodeList.collect(flwTree.getChildren().stream().filter(x -> x != mainFunc), flwTree);
    }

    private ChildNodeList<Statement> processFlywheelCreateVertex(ContextParameter context) {
        StringBuilder createVertexBuilder = new StringBuilder();
        createVertexBuilder.append("{\n");
        CompoundStatement flwMainBody = context.flwTree.getOneMainDefinitionBody();
        createVertexBuilder.append(ASTPrinter.printSimple(flwMainBody));
        if (!context.isExtendedVertexFormat) {
            createVertexBuilder.append(String.format(
                "vec3 skewedNormal = %s+vec3(0.5,0.5,0.5);\n_flw_fake_tangent = vec4(normalize(skewedNormal - %s*dot(skewedNormal, %s)).xyz,1.0);\n",
                FLW_VERTEX_NORMAL,
                FLW_VERTEX_NORMAL,
                FLW_VERTEX_NORMAL
            ));
        }
        if (context.getUseLightLut()) {
            createVertexBuilder.append(
                "FlwLightAo _flw_light;\nflw_light(flw_vertexPos.xyz, flw_vertexNormal, _flw_light);\nflw_vertexLight = _flw_light.light;\n_flw_ao = _flw_light.ao;\n"
            );
        }
        createVertexBuilder.append("\n}");
        CompoundStatement compoundStatement = this.flwTransformer.parseNodeSeparate(
            this.flwTransformer.getRootSupplier(),
            COMPOUND_STATEMENT_SHAPE,
            createVertexBuilder.toString()
        );
        return compoundStatement.getStatements();
    }

    private void replaceReferenceExpressionsWithCorrectSwizzle(
        Root root,
        SingleASTTransformer<ContextParameter> transformer,
        String name,
        String expression,
        int dimension
    ) {
        root.process(root.identifierIndex.getStream(name), identifier -> {
            ASTNode parent = identifier.getParent();
            if (parent instanceof ReferenceExpression referenceExpression) {
                if (referenceExpression.getParent() instanceof MemberAccessExpression) {
                    parent.replaceByAndDelete(transformer.parseExpression(identifier.getRoot(), expression));
                } else {
                    parent.replaceByAndDelete(transformer.parseExpression(identifier.getRoot(), getSwizzleFromDimension(expression, dimension)));
                }
            }
        });
    }

    private static String getSwizzleFromDimension(String identifierName, int dimension) {
        return identifierName + switch (dimension) {
            case 1 -> ".x";
            case 2 -> ".xy";
            case 3 -> ".xyz";
            case 4 -> ".xyzw";
            default -> "";
        };
    }

    private static String getZeroFromDimension(int dimension) {
        return switch (dimension) {
            case 1 -> "0.0";
            case 2 -> "vec2(0.0)";
            case 3 -> "vec3(0.0)";
            case 4 -> "vec4(0.0)";
            default -> "";
        };
    }

    public String patch(String irisSource, String flwSource, boolean isShadow, boolean isEmbedded, boolean isExtendedVertexFormat) {
        return this.transformer.transform(
            irisSource,
            new ContextParameter(flwSource, isShadow, isEmbedded, isExtendedVertexFormat)
        );
    }

    public static class ContextParameter implements JobParameters {
        public final boolean isShadow;
        public final boolean isEmbedded;
        public final boolean isExtendedVertexFormat;
        public final String flwVertexTemplate;
        public TranslationUnit flwTree;

        public boolean getUseLightLut() {
            return !this.isShadow && this.isEmbedded;
        }

        public ContextParameter(String flwVertexTemplate, boolean isShadow, boolean isEmbedded, boolean isExtendedVertexFormat) {
            this.flwVertexTemplate = flwVertexTemplate;
            this.isShadow = isShadow;
            this.isEmbedded = isEmbedded;
            this.isExtendedVertexFormat = isExtendedVertexFormat;
        }
    }

    private static class ReassignMatcherVisitor extends ASTBaseVisitor<Boolean> {
        private final String targetName;
        private final String targetMember;
        private boolean isTargetMemberAccess = false;

        public ReassignMatcherVisitor(String targetName, String targetMember) {
            this.targetName = targetName;
            this.targetMember = targetMember;
        }

        private boolean isTargetMemberAccess(ASTNode node) {
            return node instanceof MemberAccessExpression memberAccessExpression
                && memberAccessExpression.getMember().getName().equals(this.targetMember)
                && memberAccessExpression.getOperand() instanceof ReferenceExpression referenceExpression
                && referenceExpression.getIdentifier().getName().equals(this.targetName);
        }

        @Override
        public Boolean startVisit(ASTNode node) {
            this.isTargetMemberAccess = false;
            return super.startVisit(node);
        }

        @Override
        public Boolean visitRaw(ASTNode node) {
            if (node instanceof AssignmentExpression assignmentExpression) {
                if (assignmentExpression.getLeft() instanceof MemberAccessExpression memberAccessExpression
                    && this.isTargetMemberAccess(memberAccessExpression)) {
                    this.isTargetMemberAccess = true;
                    return assignmentExpression.getRight().accept(this);
                }
            } else if (this.isTargetMemberAccess && this.isTargetMemberAccess(node)) {
                return true;
            }
            return node.accept(this);
        }

        @Override
        public Boolean defaultResult() {
            return false;
        }

        @Override
        public Boolean aggregateResult(Boolean aggregate, Boolean nextResult) {
            return aggregate || nextResult;
        }
    }
}
