grammar CrystalFormula;

// Parser Rules
formula
    : expr EOF
    ;

expr
    : IF condition=expr THEN trueBranch=expr ELSE falseBranch=expr # IfElseExpr
    | left=expr op=(GT | LT | GTE | LTE | EQ | NEQ) right=expr      # BinaryExpr
    | FIELD                                                          # FieldRef
    | STRING                                                         # StringLiteral
    | NUMBER                                                         # NumberLiteral
    | '(' expr ')'                                                   # ParenExpr
    ;

// Lexer Rules
IF     : [I|i][F|f] ;
THEN   : [T|t][H|h][E|e][N|n] ;
ELSE   : [E|e][L|l][S|s][E|e] ;

GT     : '>' ;
LT     : '<' ;
GTE    : '>=' ;
LTE    : '<=' ;
EQ     : '=' ;
NEQ    : '<>' ;

FIELD  : '{' [a-zA-Z0-9_.]+ '}' ;
STRING : '"' .*? '"' | '\'' .*? '\'' ;
NUMBER : [0-9]+ ('.' [0-9]+)? ;
WS     : [ \t\r\n]+ -> skip ;
