package io.github.lemadane.jborrow.compiler;

import com.sun.source.tree.*;
import com.sun.source.util.*;
import javax.lang.model.element.*;
import javax.lang.model.type.*;
import javax.lang.model.util.*;
import java.util.*;

/** Symbol-based, flow-sensitive lexical checker for the explicitly documented verified subset. */
final class BorrowChecker extends TreePathScanner<Void, Void> {
    private static final String ANNOTATIONS = "io.github.lemadane.jborrow.annotations.";
    private final Trees trees;
    private final Types types;
    private final Elements elements;
    private final Diagnostics diagnostics;
    private Map<Element, Reference> references = new LinkedHashMap<>();
    private final Map<ExecutableElement, Boolean> effects = new HashMap<>();
    private final Set<ExecutableElement> checkingEffects = new HashSet<>();
    private boolean reachable = true;
    private int methodDepth;

    private enum Kind { OWNER, READER, WRITER, SCOPED }
    private record Reference(Object root, Kind kind, OwnershipState state) {
        Reference moved() { return new Reference(root, kind, OwnershipState.MOVED); }
    }

    BorrowChecker(JavacTask task, Diagnostics diagnostics) {
        trees = Trees.instance(task); types = task.getTypes(); elements = task.getElements();
        this.diagnostics = diagnostics;
    }

    private Element symbol(Tree tree) {
        if (tree == null) return null;
        TreePath path = TreePath.getPath(getCurrentPath().getCompilationUnit(), tree);
        return path == null ? null : trees.getElement(path);
    }

    private boolean annotated(Element element, String name) {
        if (element == null) return false;
        return hasAnnotation(element.getAnnotationMirrors(), name)
            || hasAnnotation(element.asType().getAnnotationMirrors(), name);
    }

    private boolean hasAnnotation(List<? extends AnnotationMirror> annotations, String name) {
        return annotations.stream().anyMatch(a -> a.getAnnotationType().toString().equals(ANNOTATIONS + name));
    }

    private void error(Tree tree, String code, String message) {
        diagnostics.error(getCurrentPath(), tree, code, message);
    }

    private ExpressionTree unwrap(ExpressionTree expression) {
        while (expression instanceof ParenthesizedTree p) expression = p.getExpression();
        return expression;
    }

    private Element binding(ExpressionTree expression) {
        expression = unwrap(expression);
        return expression instanceof IdentifierTree ? symbol(expression) : null;
    }

    private Reference reference(ExpressionTree expression) { return references.get(binding(expression)); }

    private boolean scalar(TypeMirror type) {
        if (type == null) return false;
        return type.getKind().isPrimitive() || type.getKind() == TypeKind.VOID
            || (types.asElement(type) instanceof TypeElement named && named.getQualifiedName().contentEquals("java.lang.String"));
    }

    private boolean immutable(TypeMirror type) {
        if (scalar(type)) return true;
        if (!(types.asElement(type) instanceof TypeElement cls) || !annotated(cls, "Immutable")) return false;
        return confinedType(cls) && ElementFilter.fieldsIn(cls.getEnclosedElements()).stream()
            .filter(f -> !f.getModifiers().contains(Modifier.STATIC))
            .allMatch(f -> f.getModifiers().contains(Modifier.FINAL));
    }

    /** No inherited mutable state, hidden array aliases, inner-class outer references, or extensible dispatch. */
    private boolean confinedType(TypeElement cls) {
        if (!cls.getModifiers().contains(Modifier.FINAL)) return false;
        if (cls.getNestingKind() != NestingKind.TOP_LEVEL && !cls.getModifiers().contains(Modifier.STATIC)) return false;
        if (!cls.getSuperclass().toString().equals("java.lang.Object")) return false;
        for (VariableElement field : ElementFilter.fieldsIn(cls.getEnclosedElements())) {
            if (!field.getModifiers().contains(Modifier.STATIC) && !scalar(field.asType())) return false;
        }
        TreePath path = trees.getPath(cls);
        if (path == null || !(path.getLeaf() instanceof ClassTree tree)) return false;
        for (Tree member : tree.getMembers()) {
            if (member instanceof BlockTree block && !block.isStatic()) return false;
            if (member instanceof VariableTree field && !field.getModifiers().getFlags().contains(Modifier.STATIC)
                && field.getInitializer() != null && !(field.getInitializer() instanceof LiteralTree)) return false;
        }
        return true;
    }

    private boolean supportedType(Element variable, Tree location) {
        if (variable != null && types.asElement(variable.asType()) instanceof TypeElement cls && confinedType(cls)) return true;
        error(location, "JB010", "Tracked values require a source-visible final class with scalar/String fields and no inherited state. Simplify the type or use an unverified boundary.");
        return false;
    }

    private void access(Element element, Tree location, boolean mutation) {
        Reference ref = references.get(element);
        if (ref == null) return;
        if (ref.state != OwnershipState.OWNED) {
            error(location, "JB001", "Use of moved or possibly moved reference '" + element.getSimpleName() + "'. Assign a fresh owned value first.");
            return;
        }
        if (mutation && ref.kind == Kind.READER)
            error(location, "JB005", "Mutation through an immutable borrow. Request an exclusive mutable borrow.");
        for (var entry : references.entrySet()) {
            Reference other = entry.getValue();
            if (entry.getKey().equals(element) || other.state != OwnershipState.OWNED || !other.root.equals(ref.root)) continue;
            if (other.kind == Kind.WRITER)
                error(location, "JB003", "Access conflicts with an active mutable borrow. End that borrow's block first.");
            if (mutation && other.kind == Kind.READER)
                error(location, "JB002", "Mutation or transfer conflicts with an active immutable borrow. End the borrow's block first.");
        }
    }

    private void borrow(Element destination, ExpressionTree source, Kind kind, Tree location) {
        Element origin = binding(source);
        Reference ref = references.get(origin);
        if (ref == null) {
            error(location, "JB007", "Borrow source is not a verified owner. Introduce a fresh @Owned local.");
            scan(source, null); return;
        }
        access(origin, location, kind == Kind.WRITER);
        if (ref.kind != Kind.OWNER) {
            error(location, "JB010", "Reborrowing is not supported. Borrow directly from the owner.");
        }
        references.put(destination, new Reference(ref.root, kind, OwnershipState.OWNED));
    }

    private boolean moveCall(ExpressionTree expression) {
        expression = unwrap(expression);
        if (!(expression instanceof MethodInvocationTree call)) return false;
        return symbol(call.getMethodSelect()) instanceof ExecutableElement method
            && method.getEnclosingElement().toString().equals("io.github.lemadane.jborrow.JBorrow")
            && method.getSimpleName().contentEquals("move");
    }

    private Reference take(ExpressionTree expression, Tree location) {
        Element source = binding(expression);
        Reference ref = references.get(source);
        if (ref == null) {
            error(location, "JB007", "Transfer requires a verified owned binding."); scan(expression, null); return null;
        }
        access(source, location, true);
        if (ref.kind != Kind.OWNER) error(location, "JB004", "A borrow or scoped resource cannot transfer ownership.");
        references.put(source, ref.moved());
        return new Reference(ref.root, Kind.OWNER, OwnershipState.OWNED);
    }

    private Reference ownedValue(ExpressionTree expression, Tree location) {
        expression = unwrap(expression);
        if (moveCall(expression)) {
            var call = (MethodInvocationTree) expression;
            return take(call.getArguments().getFirst(), location);
        }
        if (expression instanceof NewClassTree creation && creation.getClassBody() == null) {
            scan(creation.getIdentifier(), null);
            Element constructor = symbol(creation);
            if (!(constructor instanceof ExecutableElement method) || !verifiedEffect(method))
                error(location, "JB007", "Constructor confinement cannot be verified. Use a source-visible non-escaping constructor.");
            creation.getArguments().forEach(a -> scan(a, null));
            return new Reference(creation, Kind.OWNER, OwnershipState.OWNED);
        }
        error(location, "JB008", "Ownership requires fresh construction or JBorrow.move(owner); aliasing is forbidden.");
        scan(expression, null);
        return new Reference(location, Kind.OWNER, OwnershipState.UNKNOWN);
    }

    @Override public Void visitClass(ClassTree tree, Void unused) {
        if (methodDepth > 0) {
            rejectCaptures(tree);
            if (involvesTracking(tree)) error(tree, "JB010", "Local classes using tracked references are unsupported. Use a static nested class.");
            int savedDepth = methodDepth;
            methodDepth = 0;
            super.visitClass(tree, unused);
            methodDepth = savedDepth;
            return null;
        }
        Element cls = symbol(tree);
        if (annotated(cls, "Immutable") && !immutable(cls.asType()))
            error(tree, "JB011", "@Immutable requires a final source-visible class with final scalar/String fields.");
        return super.visitClass(tree, unused);
    }

    @Override public Void visitMethod(MethodTree tree, Void unused) {
        Map<Element, Reference> saved = references;
        boolean previousReachability = reachable;
        references = new LinkedHashMap<>(); reachable = true; methodDepth++;
        Element element = symbol(tree);
        if (element instanceof ExecutableElement method) {
            validateOverride(method, tree);
            scan(tree.getReturnType(), null);
            if (tree.getReceiverParameter() != null) scan(tree.getReceiverParameter().getType(), null);
            tree.getTypeParameters().forEach(t -> scan(t, null));
            if (annotated(method, "ReadOnly") && annotated(method, "Mutating"))
                error(tree, "JB009", "A method cannot be both @ReadOnly and @Mutating.");
            for (String contract : List.of("Owned", "Borrowed", "MutableBorrow", "Scoped"))
                if (hasAnnotation(method.getReturnType().getAnnotationMirrors(), contract))
                    error(tree, "JB010", "Ownership-annotated return types are unsupported. Return immutable scalar snapshots.");
            if ((annotated(method, "ReadOnly") || annotated(method, "Mutating") || annotated(method, "NoEscape"))
                && !verifiedEffect(method))
                error(tree, "JB009", "Method effect/non-escape contract cannot be verified. Use scalar effects and verified calls only.");
            if (annotated(method, "Move"))
                error(tree, "JB010", "User-defined @Move intrinsics are unsupported; use JBorrow.move.");
            for (VariableTree parameter : tree.getParameters()) {
                Element p = symbol(parameter);
                Kind kind = kind(p);
                long contracts = List.of("Owned", "Borrowed", "MutableBorrow", "Consumes", "Scoped", "Shared")
                    .stream().filter(a -> annotated(p, a)).count();
                if (contracts > 1) error(parameter, "JB009", "Conflicting parameter ownership contracts.");
                if (kind != null && tree.getBody() == null && method.getModifiers().contains(Modifier.NATIVE))
                    error(parameter, "JB007", "Native ownership contracts cannot be verified.");
                if (kind == null && !annotated(p, "Shared")) scan(parameter.getType(), null);
                if (kind != null) {
                    if (kind == Kind.SCOPED) error(parameter, "JB010", "Static scoped parameter lifetimes are unsupported.");
                    supportedType(p, parameter);
                    references.put(p, new Reference(p, kind, OwnershipState.OWNED));
                }
                if (annotated(p, "Shared") && !immutable(p.asType()))
                    error(parameter, "JB011", "@Shared requires a verified deeply immutable value.");
                if (annotated(p, "NoEscape") && kind == null && !scalar(p.asType()))
                    error(parameter, "JB010", "@NoEscape reference parameters require @Borrowed or @MutableBorrow.");
            }
        }
        scan(tree.getBody(), null);
        methodDepth--; references = saved; reachable = previousReachability;
        return null;
    }

    private Kind kind(Element element) {
        if (annotated(element, "Borrowed")) return Kind.READER;
        if (annotated(element, "MutableBorrow")) return Kind.WRITER;
        if (annotated(element, "Scoped")) return Kind.SCOPED;
        if (annotated(element, "Owned") || annotated(element, "Consumes")) return Kind.OWNER;
        return null;
    }

    private void validateOverride(ExecutableElement method, Tree location) {
        if (!(method.getEnclosingElement() instanceof TypeElement cls)) return;
        for (TypeMirror supertype : types.directSupertypes(cls.asType())) {
            if (!(types.asElement(supertype) instanceof TypeElement parent)) continue;
            for (ExecutableElement base : ElementFilter.methodsIn(elements.getAllMembers(parent))) {
                if (!elements.overrides(method, base, cls)) continue;
                boolean same = annotated(method, "ReadOnly") == annotated(base, "ReadOnly")
                    && annotated(method, "Mutating") == annotated(base, "Mutating")
                    && annotated(method, "NoEscape") == annotated(base, "NoEscape");
                for (int i = 0; i < method.getParameters().size(); i++)
                    same &= kind(method.getParameters().get(i)) == kind(base.getParameters().get(i));
                if (!same) error(location, "JB009", "Override changes an ownership/effect contract. Preserve the inherited contract exactly.");
            }
        }
    }

    @Override public Void visitVariable(VariableTree tree, Void unused) {
        Element variable = symbol(tree);
        Kind kind = kind(variable);
        if (kind == null && !annotated(variable, "Shared")) scan(tree.getType(), null);
        long contracts = List.of("Owned", "Borrowed", "MutableBorrow", "Consumes", "Scoped", "Shared")
            .stream().filter(a -> annotated(variable, a)).count();
        if (contracts > 1) error(tree, "JB009", "Conflicting reference annotations. Select one ownership contract.");
        if (annotated(variable, "Shared") && !immutable(variable.asType()))
            error(tree, "JB011", "@Shared requires a verified deeply immutable value.");
        if (kind != null && variable != null && variable.getKind() == ElementKind.FIELD) {
            error(tree, "JB010", "Tracked fields are unsupported. Keep ownership in local variables or parameters.");
            return null;
        }
        if (kind == null) { scan(tree.getInitializer(), null); return null; }
        supportedType(variable, tree);
        ExpressionTree initializer = tree.getInitializer();
        if (initializer == null) {
            references.put(variable, new Reference(variable, kind, OwnershipState.UNKNOWN)); return null;
        }
        if (kind == Kind.READER || kind == Kind.WRITER) borrow(variable, initializer, kind, tree);
        else if (kind == Kind.SCOPED) {
            error(tree, "JB010", "Static scoped-resource lifetime verification is not yet supported. ResourceScope provides cleanup only.");
            scan(initializer, null);
        } else {
            Reference ref = ownedValue(initializer, tree);
            if (ref != null) references.put(variable, ref);
        }
        return null;
    }

    @Override public Void visitBlock(BlockTree tree, Void unused) {
        Set<Element> before = new HashSet<>(references.keySet());
        for (StatementTree statement : tree.getStatements()) {
            if (!reachable) break;
            scan(statement, null);
        }
        references.keySet().retainAll(before);
        return null;
    }

    @Override public Void visitAnnotation(AnnotationTree tree, Void unused) {
        Element annotation = symbol(tree.getAnnotationType());
        if (annotation != null && Set.of("Owned", "Borrowed", "MutableBorrow", "Scoped", "Shared")
            .stream().anyMatch(name -> annotation.toString().equals(ANNOTATIONS + name)))
            error(tree, "JB010", "Ownership annotations in this type position are unsupported. Annotate a local binding or method parameter.");
        return null;
    }

    @Override public Void visitIdentifier(IdentifierTree tree, Void unused) {
        Element variable = symbol(tree);
        if (references.containsKey(variable)) {
            access(variable, tree, false);
            error(tree, "JB004", "Raw tracked reference may escape or create an alias. Use a borrow contract, scalar member access, or move.");
        }
        return null;
    }

    @Override public Void visitMemberSelect(MemberSelectTree tree, Void unused) {
        Reference ref = reference(tree.getExpression());
        if (ref != null) {
            access(binding(tree.getExpression()), tree, false);
            Element member = symbol(tree);
            if (member == null || !scalar(member.asType()))
                error(tree, "JB004", "Member access may expose a nested mutable alias. Return a scalar or String value.");
        } else scan(tree.getExpression(), null);
        return null;
    }

    private void writeTarget(ExpressionTree target) {
        target = unwrap(target);
        if (target instanceof MemberSelectTree member && reference(member.getExpression()) != null) {
            access(binding(member.getExpression()), target, true);
            Element field = symbol(member);
            if (field == null || !scalar(field.asType())) error(target, "JB004", "Nested reference writes are unsupported.");
        } else scan(target, null);
    }

    @Override public Void visitAssignment(AssignmentTree tree, Void unused) {
        Element variable = binding(tree.getVariable());
        Reference previous = references.get(variable);
        if (previous != null) {
            if (!(getCurrentPath().getParentPath().getLeaf() instanceof ExpressionStatementTree))
                error(tree, "JB004", "An owned assignment cannot be used as a reference-valued expression. Reassign in a separate statement.");
            if (previous.kind != Kind.OWNER) error(tree, "JB010", "Borrow bindings cannot be reassigned. Create a new lexical borrow.");
            if (previous.state == OwnershipState.OWNED) access(variable, tree, true);
            Reference next = ownedValue(tree.getExpression(), tree);
            if (next != null) references.put(variable, next);
        } else { writeTarget(tree.getVariable()); scan(tree.getExpression(), null); }
        return null;
    }

    @Override public Void visitCompoundAssignment(CompoundAssignmentTree tree, Void unused) {
        writeTarget(tree.getVariable()); scan(tree.getExpression(), null); return null;
    }

    @Override public Void visitUnary(UnaryTree tree, Void unused) {
        switch (tree.getKind()) {
            case PREFIX_INCREMENT, PREFIX_DECREMENT, POSTFIX_INCREMENT, POSTFIX_DECREMENT -> writeTarget(tree.getExpression());
            default -> scan(tree.getExpression(), null);
        }
        return null;
    }

    @Override public Void visitMethodInvocation(MethodInvocationTree tree, Void unused) {
        if (!(symbol(tree.getMethodSelect()) instanceof ExecutableElement method)) return super.visitMethodInvocation(tree, unused);
        if (moveCall(tree)) {
            error(tree, "JB008", "JBorrow.move must initialize or reassign an @Owned binding.");
            tree.getArguments().forEach(a -> scan(a, null)); return null;
        }
        if (tree.getMethodSelect() instanceof MemberSelectTree select) {
            Reference receiver = reference(select.getExpression());
            if (receiver != null) {
                boolean readOnly = annotated(method, "ReadOnly");
                access(binding(select.getExpression()), tree, !readOnly);
                if ((!readOnly && !annotated(method, "Mutating")) || !verifiedEffect(method))
                    error(tree, "JB007", "Receiver method has no verified effect contract. Add and verify @ReadOnly or @Mutating.");
                if (!scalar(method.getReturnType())) error(tree, "JB004", "Tracked receiver may return a mutable alias. Return a scalar or String.");
            } else scan(select.getExpression(), null);
        }
        // Simultaneous parameter borrows last through the entire invocation, not just argument evaluation.
        if (method.getEnclosingElement().toString().equals("io.github.lemadane.jborrow.JBorrow")
            && method.getSimpleName().contentEquals("scope")
            || method.getEnclosingElement().toString().equals("io.github.lemadane.jborrow.ResourceScope")
            && method.getSimpleName().contentEquals("own"))
            error(tree, "JB010", "Resource cleanup is implemented, but static scoped-resource escape verification is unsupported. Keep cleanup in an explicitly unverified adapter.");
        List<Element> temporaryBorrows = new ArrayList<>();
        if (tree.getMethodSelect() instanceof MemberSelectTree select) {
            Reference receiver = reference(select.getExpression());
            if (receiver != null) {
                if (references.containsKey(method))
                    error(tree, "JB010", "Nested invocation of the same tracked receiver method is unsupported. Compute scalar arguments first.");
                else {
                    Kind reservation = annotated(method, "ReadOnly") ? Kind.READER : Kind.WRITER;
                    references.put(method, new Reference(receiver.root, reservation, OwnershipState.OWNED));
                    temporaryBorrows.add(method);
                }
            }
        }
        Map<Object, Kind> arguments = new HashMap<>();
        for (int i = 0; i < tree.getArguments().size(); i++) {
            ExpressionTree argument = tree.getArguments().get(i);
            Reference ref = reference(argument);
            VariableElement parameter = i < method.getParameters().size() ? method.getParameters().get(i) : null;
            Kind contract = kind(parameter);
            if (ref == null) {
                if (contract != null) error(argument, "JB007", "Ownership-aware parameters require a tracked argument. Establish an @Owned local first.");
                scan(argument, null); continue;
            }
            if (tree.getMethodSelect() instanceof MemberSelectTree receiverSelect) {
                Reference receiver = reference(receiverSelect.getExpression());
                if (receiver != null && receiver.root.equals(ref.root))
                    error(argument, "JB003", "Receiver and argument share an ownership root. Use distinct owners.");
            }
            Element source = binding(argument);
            access(source, argument, contract == Kind.WRITER || contract == Kind.OWNER);
            if (contract == null || contract == Kind.SCOPED || !callContractVerified(method)) {
                error(argument, "JB007", "Ownership cannot be verified across this call. Use a source-visible final/static method with verified parameter contracts.");
                continue;
            }
            Kind prior = arguments.putIfAbsent(ref.root, contract);
            if (prior != null && (prior != Kind.READER || contract != Kind.READER))
                error(argument, "JB003", "Arguments alias during an exclusive borrow or transfer. Pass distinct owners.");
            if (contract == Kind.WRITER && ref.kind == Kind.READER)
                error(argument, "JB005", "A read-only borrow cannot satisfy a mutable parameter.");
            if (contract == Kind.OWNER) take(argument, argument);
            // Parameter symbols are unique temporary identities; nested argument calls see these borrows.
            else if (parameter != null && !references.containsKey(parameter)) {
                references.put(parameter, new Reference(ref.root, contract, OwnershipState.OWNED));
                temporaryBorrows.add(parameter);
            }
        }
        temporaryBorrows.forEach(references::remove);
        return null;
    }

    private boolean callContractVerified(ExecutableElement method) {
        TreePath path = trees.getPath(method);
        if (path == null || !(path.getLeaf() instanceof MethodTree declaration) || declaration.getBody() == null) return false;
        return method.getModifiers().contains(Modifier.STATIC) || method.getModifiers().contains(Modifier.FINAL)
            || method.getModifiers().contains(Modifier.PRIVATE)
            || method.getEnclosingElement().getModifiers().contains(Modifier.FINAL);
    }

    @Override public Void visitNewClass(NewClassTree tree, Void unused) {
        scan(tree.getIdentifier(), null);
        scan(tree.getEnclosingExpression(), null);
        tree.getArguments().forEach(a -> scan(a, null));
        if (tree.getClassBody() != null) {
            rejectCaptures(tree.getClassBody());
            scan(tree.getClassBody(), null);
        }
        return null;
    }

    private void rejectCaptures(Tree tree) {
        new TreeScanner<Void, Void>() {
            @Override public Void visitIdentifier(IdentifierTree identifier, Void ignored) {
                Element variable = symbol(identifier);
                if (references.containsKey(variable)) error(identifier, "JB006", "Tracked reference captured by a callback/class. Pass immutable scalar snapshots instead.");
                return null;
            }
        }.scan(tree, null);
    }

    @Override public Void visitLambdaExpression(LambdaExpressionTree tree, Void unused) {
        rejectCaptures(tree);
        // Check declarations inside otherwise untracked callbacks as an independent lexical body.
        Map<Element, Reference> saved = references;
        boolean before = reachable;
        references = new LinkedHashMap<>(); reachable = true;
        for (VariableTree parameter : tree.getParameters()) {
            if (kind(symbol(parameter)) != null) error(parameter, "JB010", "Ownership contracts on lambda parameters are unsupported. Use a named static method.");
        }
        scan(tree.getBody(), null);
        references = saved; reachable = before;
        return null;
    }

    @Override public Void visitMemberReference(MemberReferenceTree tree, Void unused) {
        rejectCaptures(tree); scan(tree.getQualifierExpression(), null); return null;
    }

    private Map<Element, Reference> copy() { return new LinkedHashMap<>(references); }

    private Map<Element, Reference> merge(Map<Element, Reference> left, Map<Element, Reference> right) {
        Map<Element, Reference> result = new LinkedHashMap<>();
        for (var entry : left.entrySet()) {
            Reference a = entry.getValue(), b = right.get(entry.getKey());
            if (b == null || !a.equals(b)) result.put(entry.getKey(), new Reference(a.root, a.kind, OwnershipState.INVALID));
            else result.put(entry.getKey(), a);
        }
        return result;
    }

    @Override public Void visitIf(IfTree tree, Void unused) {
        scan(tree.getCondition(), null);
        var before = copy();
        scan(tree.getThenStatement(), null);
        var left = copy(); boolean leftReachable = reachable;
        references = before; reachable = true;
        scan(tree.getElseStatement(), null);
        boolean rightReachable = reachable;
        references = leftReachable ? (rightReachable ? merge(left, references) : left) : references;
        reachable = leftReachable || rightReachable;
        return null;
    }

    @Override public Void visitConditionalExpression(ConditionalExpressionTree tree, Void unused) {
        scan(tree.getCondition(), null);
        var before = copy(); scan(tree.getTrueExpression(), null); var left = copy();
        references = before; scan(tree.getFalseExpression(), null); references = merge(left, references);
        return null;
    }

    @Override public Void visitBinary(BinaryTree tree, Void unused) {
        scan(tree.getLeftOperand(), null);
        var before = copy(); scan(tree.getRightOperand(), null);
        if (tree.getKind() == Tree.Kind.CONDITIONAL_AND || tree.getKind() == Tree.Kind.CONDITIONAL_OR)
            references = merge(before, references);
        return null;
    }

    private void loop(Tree location, ExpressionTree condition, StatementTree body, List<? extends ExpressionStatementTree> updates) {
        var entry = copy();
        var head = copy();
        for (int iteration = 0; iteration < 32; iteration++) {
            references = new LinkedHashMap<>(head); reachable = true;
            scan(condition, null); scan(body, null);
            for (var update : updates) scan(update, null);
            var next = merge(entry, references);
            if (next.equals(head)) { references = next; reachable = true; return; }
            head = next;
        }
        error(location, "JB010", "Loop ownership state did not converge. Simplify the loop.");
        references = head; reachable = true;
    }

    @Override public Void visitWhileLoop(WhileLoopTree tree, Void unused) {
        loop(tree, tree.getCondition(), tree.getStatement(), List.of()); return null;
    }
    @Override public Void visitForLoop(ForLoopTree tree, Void unused) {
        Set<Element> before = new HashSet<>(references.keySet());
        tree.getInitializer().forEach(t -> scan(t, null));
        loop(tree, tree.getCondition(), tree.getStatement(), tree.getUpdate());
        references.keySet().retainAll(before); return null;
    }
    @Override public Void visitDoWhileLoop(DoWhileLoopTree tree, Void unused) {
        loop(tree, tree.getCondition(), tree.getStatement(), List.of()); return null;
    }
    @Override public Void visitEnhancedForLoop(EnhancedForLoopTree tree, Void unused) {
        scan(tree.getExpression(), null); scan(tree.getVariable(), null);
        loop(tree, null, tree.getStatement(), List.of()); return null;
    }

    private boolean involvesTracking(Tree tree) {
        boolean[] found = {false};
        new TreeScanner<Void, Void>() {
            @Override public Void visitIdentifier(IdentifierTree t, Void p) {
                if (references.containsKey(symbol(t))) found[0] = true;
                return null;
            }
            @Override public Void visitVariable(VariableTree t, Void p) {
                if (kind(symbol(t)) != null) found[0] = true;
                return super.visitVariable(t, p);
            }
        }.scan(tree, null);
        return found[0];
    }

    private void unsupportedFlow(Tree tree) {
        if (involvesTracking(tree)) error(tree, "JB010", "Tracked references in switch/exception/labeled control flow are not yet verified. Extract a straight-line verified method.");
    }
    @Override public Void visitSwitch(SwitchTree tree, Void p) {
        unsupportedFlow(tree); var before = copy(); boolean live = reachable;
        super.visitSwitch(tree, p); references = before; reachable = live; return null;
    }
    @Override public Void visitSwitchExpression(SwitchExpressionTree tree, Void p) {
        unsupportedFlow(tree); var before = copy(); boolean live = reachable;
        super.visitSwitchExpression(tree, p); references = before; reachable = live; return null;
    }
    @Override public Void visitTry(TryTree tree, Void p) {
        unsupportedFlow(tree); var before = copy(); boolean live = reachable;
        super.visitTry(tree, p); references = before; reachable = live; return null;
    }
    @Override public Void visitLabeledStatement(LabeledStatementTree tree, Void p) {
        unsupportedFlow(tree); var before = copy(); boolean live = reachable;
        super.visitLabeledStatement(tree, p); references = before; reachable = live; return null;
    }
    @Override public Void visitBreak(BreakTree tree, Void p) {
        if (!references.isEmpty()) error(tree, "JB010", "Break with live tracked bindings is unsupported. Extract a verified method.");
        return null;
    }
    @Override public Void visitContinue(ContinueTree tree, Void p) {
        if (!references.isEmpty()) error(tree, "JB010", "Continue with live tracked bindings is unsupported. Extract a verified method.");
        return null;
    }
    @Override public Void visitReturn(ReturnTree tree, Void p) { scan(tree.getExpression(), null); reachable = false; return null; }
    @Override public Void visitThrow(ThrowTree tree, Void p) { scan(tree.getExpression(), null); reachable = false; return null; }

    /** Receiver effects are verified structurally, without getter-name heuristics or binary annotation trust. */
    private boolean verifiedEffect(ExecutableElement method) {
        if (effects.containsKey(method)) return effects.get(method);
        if (!checkingEffects.add(method)) return false;
        TreePath path = trees.getPath(method);
        if (path == null || !(path.getLeaf() instanceof MethodTree declaration) || declaration.getBody() == null) {
            checkingEffects.remove(method); return false;
        }
        boolean constructor = method.getKind() == ElementKind.CONSTRUCTOR;
        boolean readOnly = annotated(method, "ReadOnly");
        boolean[] valid = {constructor || readOnly || annotated(method, "Mutating") || annotated(method, "NoEscape")};
        new TreePathScanner<Void, Void>() {
            private Element sym() { return trees.getElement(getCurrentPath()); }
            private boolean scalarTree(ExpressionTree tree) {
                return scalar(trees.getTypeMirror(new TreePath(getCurrentPath(), tree)));
            }
            @Override public Void visitIdentifier(IdentifierTree tree, Void p) {
                if (tree.getName().contentEquals("this") || tree.getName().contentEquals("super")) valid[0] = false;
                Element element = sym();
                if (element != null && element.getKind() == ElementKind.FIELD && !scalar(element.asType())) valid[0] = false;
                return null;
            }
            @Override public Void visitMemberSelect(MemberSelectTree tree, Void p) {
                Element element = sym();
                if (element != null && element.getKind() == ElementKind.FIELD && !scalar(element.asType())) valid[0] = false;
                if (tree.getExpression() instanceof IdentifierTree id && id.getName().contentEquals("this")) return null;
                return super.visitMemberSelect(tree, p);
            }
            private void checkWrite(ExpressionTree target) {
                Element targetElement = trees.getElement(new TreePath(getCurrentPath(), target));
                if (targetElement == null || !scalar(targetElement.asType())) valid[0] = false;
                if (readOnly && targetElement != null && targetElement.getKind() == ElementKind.FIELD) valid[0] = false;
            }
            @Override public Void visitAssignment(AssignmentTree tree, Void p) {
                checkWrite(tree.getVariable()); return super.visitAssignment(tree, p);
            }
            @Override public Void visitCompoundAssignment(CompoundAssignmentTree tree, Void p) {
                checkWrite(tree.getVariable()); return super.visitCompoundAssignment(tree, p);
            }
            @Override public Void visitUnary(UnaryTree tree, Void p) {
                switch (tree.getKind()) {
                    case PREFIX_INCREMENT, PREFIX_DECREMENT, POSTFIX_INCREMENT, POSTFIX_DECREMENT -> checkWrite(tree.getExpression());
                    default -> { }
                }
                return super.visitUnary(tree, p);
            }
            @Override public Void visitReturn(ReturnTree tree, Void p) {
                if (tree.getExpression() != null && !scalarTree(tree.getExpression())) valid[0] = false;
                return super.visitReturn(tree, p);
            }
            @Override public Void visitMethodInvocation(MethodInvocationTree tree, Void p) {
                Element target = trees.getElement(new TreePath(getCurrentPath(), tree.getMethodSelect()));
                if (target instanceof ExecutableElement called) {
                    String owner = called.getEnclosingElement().toString();
                    if (constructor && owner.equals("java.lang.Object") && called.getKind() == ElementKind.CONSTRUCTOR) return null;
                    // Deliberately tiny trusted JDK allowlist: immutable String operations returning scalars.
                    if (owner.equals("java.lang.String") && scalar(called.getReturnType())
                        && Set.of("length", "isEmpty", "charAt", "equals", "hashCode", "substring").contains(called.getSimpleName().toString()))
                        return super.visitMethodInvocation(tree, p);
                }
                valid[0] = false; return super.visitMethodInvocation(tree, p);
            }
            @Override public Void visitNewClass(NewClassTree tree, Void p) { valid[0] = false; return null; }
            @Override public Void visitLambdaExpression(LambdaExpressionTree tree, Void p) { valid[0] = false; return null; }
            @Override public Void visitMemberReference(MemberReferenceTree tree, Void p) { valid[0] = false; return null; }
            @Override public Void visitSynchronized(SynchronizedTree tree, Void p) { valid[0] = false; return null; }
            @Override public Void visitThrow(ThrowTree tree, Void p) { valid[0] = false; return super.visitThrow(tree, p); }
        }.scan(path, null);
        checkingEffects.remove(method);
        effects.put(method, valid[0]);
        return valid[0];
    }
}
