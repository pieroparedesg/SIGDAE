-- 20_sql_injection_demo.sql
CREATE OR REPLACE FUNCTION search_complaints_unsafe (p_text IN VARCHAR2)
RETURN SYS_REFCURSOR IS
  c SYS_REFCURSOR;
BEGIN
  OPEN c FOR
    'SELECT id, identity_protected, SUBSTR(description, 1, 30) AS description
       FROM complaint
      WHERE identity_protected = ''N'' AND description LIKE ''%' || p_text || '%''';
  RETURN c;
END;
/

CREATE OR REPLACE FUNCTION search_complaints_safe (p_text IN VARCHAR2)
RETURN SYS_REFCURSOR IS
  c SYS_REFCURSOR;
BEGIN
  OPEN c FOR
    'SELECT id, identity_protected, SUBSTR(description, 1, 30) AS description
       FROM complaint
      WHERE identity_protected = ''N'' AND description LIKE :1'
    USING '%' || p_text || '%';
  RETURN c;
END;
/

-- Attack test
SET SERVEROUTPUT ON
DECLARE
  c        SYS_REFCURSOR;
  v_id     complaint.id%TYPE;
  v_prot   complaint.identity_protected%TYPE;
  v_desc   VARCHAR2(30);
  v_total  PLS_INTEGER;
  v_y      PLS_INTEGER;
  v_input  VARCHAR2(50) := q'[' OR 1=1 --]';
BEGIN
  FOR i IN 1 .. 2 LOOP
    v_total := 0; v_y := 0;
    IF i = 1 THEN c := search_complaints_unsafe(v_input);
    ELSE          c := search_complaints_safe(v_input);
    END IF;
    LOOP
      FETCH c INTO v_id, v_prot, v_desc;
      EXIT WHEN c%NOTFOUND;
      v_total := v_total + 1;
      IF v_prot = 'Y' THEN v_y := v_y + 1; END IF;
    END LOOP;
    CLOSE c;
    DBMS_OUTPUT.PUT_LINE(CASE i WHEN 1 THEN 'Versión vulnerable: '
                                ELSE 'Versión con bind:   ' END
      || v_total || ' filas, ' || v_y || ' con identidad protegida');
  END LOOP;
END;
/
