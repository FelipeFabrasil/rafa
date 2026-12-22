-- Limpeza segura dos cadastros de demonstração do Studio Movimente.
-- Não rode isto neste PR: o banco vivo não deve ser alterado daqui.
--
-- A linha só é demonstração quando nome, telefone e e-mail batem juntos:
--   Ana Beatriz Costa    11900000001  ana.costa@exemplo.local
--   Bruno Henrique Lima  11900000002  bruno.lima@exemplo.local
--   Camila Duarte        11900000003  camila.duarte@exemplo.local
--   Diego Martins        11900000004  diego.martins@exemplo.local
--   Elena Souza          11900000005  elena.souza@exemplo.local
--   Fabio Nogueira       11900000006  fabio.nogueira@exemplo.local
--
-- Cadastro real com o mesmo nome, mas outro telefone ou e-mail, permanece.
-- Se a equipe editou telefone ou e-mail de um exemplo, a linha também permanece.
-- staff_accounts (rafaela e demais logins) não entra neste script.
-- Não há DELETE FROM patients sem WHERE.

-- 1) Conferir antes de apagar
SELECT id, name, phone, email, kind, status
FROM patients
WHERE (name = 'Ana Beatriz Costa' AND phone = '11900000001' AND email = 'ana.costa@exemplo.local')
   OR (name = 'Bruno Henrique Lima' AND phone = '11900000002' AND email = 'bruno.lima@exemplo.local')
   OR (name = 'Camila Duarte' AND phone = '11900000003' AND email = 'camila.duarte@exemplo.local')
   OR (name = 'Diego Martins' AND phone = '11900000004' AND email = 'diego.martins@exemplo.local')
   OR (name = 'Elena Souza' AND phone = '11900000005' AND email = 'elena.souza@exemplo.local')
   OR (name = 'Fabio Nogueira' AND phone = '11900000006' AND email = 'fabio.nogueira@exemplo.local')
ORDER BY id;

-- 2) Só depois da conferência, e com backup feito:
BEGIN;

DELETE FROM message_logs
WHERE patient_id IN (
    SELECT id FROM patients
    WHERE (name = 'Ana Beatriz Costa' AND phone = '11900000001' AND email = 'ana.costa@exemplo.local')
       OR (name = 'Bruno Henrique Lima' AND phone = '11900000002' AND email = 'bruno.lima@exemplo.local')
       OR (name = 'Camila Duarte' AND phone = '11900000003' AND email = 'camila.duarte@exemplo.local')
       OR (name = 'Diego Martins' AND phone = '11900000004' AND email = 'diego.martins@exemplo.local')
       OR (name = 'Elena Souza' AND phone = '11900000005' AND email = 'elena.souza@exemplo.local')
       OR (name = 'Fabio Nogueira' AND phone = '11900000006' AND email = 'fabio.nogueira@exemplo.local')
  )
   OR appointment_id IN (
    SELECT a.id FROM appointments a
    JOIN patients p ON p.id = a.patient_id
    WHERE (p.name = 'Ana Beatriz Costa' AND p.phone = '11900000001' AND p.email = 'ana.costa@exemplo.local')
       OR (p.name = 'Bruno Henrique Lima' AND p.phone = '11900000002' AND p.email = 'bruno.lima@exemplo.local')
       OR (p.name = 'Camila Duarte' AND p.phone = '11900000003' AND p.email = 'camila.duarte@exemplo.local')
       OR (p.name = 'Diego Martins' AND p.phone = '11900000004' AND p.email = 'diego.martins@exemplo.local')
       OR (p.name = 'Elena Souza' AND p.phone = '11900000005' AND p.email = 'elena.souza@exemplo.local')
       OR (p.name = 'Fabio Nogueira' AND p.phone = '11900000006' AND p.email = 'fabio.nogueira@exemplo.local')
  )
   OR fee_id IN (
    SELECT f.id FROM monthly_fees f
    JOIN patients p ON p.id = f.patient_id
    WHERE (p.name = 'Ana Beatriz Costa' AND p.phone = '11900000001' AND p.email = 'ana.costa@exemplo.local')
       OR (p.name = 'Bruno Henrique Lima' AND p.phone = '11900000002' AND p.email = 'bruno.lima@exemplo.local')
       OR (p.name = 'Camila Duarte' AND p.phone = '11900000003' AND p.email = 'camila.duarte@exemplo.local')
       OR (p.name = 'Diego Martins' AND p.phone = '11900000004' AND p.email = 'diego.martins@exemplo.local')
       OR (p.name = 'Elena Souza' AND p.phone = '11900000005' AND p.email = 'elena.souza@exemplo.local')
       OR (p.name = 'Fabio Nogueira' AND p.phone = '11900000006' AND p.email = 'fabio.nogueira@exemplo.local')
  );

DELETE FROM monthly_fees
WHERE patient_id IN (
  SELECT id FROM patients
  WHERE (name = 'Ana Beatriz Costa' AND phone = '11900000001' AND email = 'ana.costa@exemplo.local')
     OR (name = 'Bruno Henrique Lima' AND phone = '11900000002' AND email = 'bruno.lima@exemplo.local')
     OR (name = 'Camila Duarte' AND phone = '11900000003' AND email = 'camila.duarte@exemplo.local')
     OR (name = 'Diego Martins' AND phone = '11900000004' AND email = 'diego.martins@exemplo.local')
     OR (name = 'Elena Souza' AND phone = '11900000005' AND email = 'elena.souza@exemplo.local')
     OR (name = 'Fabio Nogueira' AND phone = '11900000006' AND email = 'fabio.nogueira@exemplo.local')
);

DELETE FROM appointments
WHERE patient_id IN (
  SELECT id FROM patients
  WHERE (name = 'Ana Beatriz Costa' AND phone = '11900000001' AND email = 'ana.costa@exemplo.local')
     OR (name = 'Bruno Henrique Lima' AND phone = '11900000002' AND email = 'bruno.lima@exemplo.local')
     OR (name = 'Camila Duarte' AND phone = '11900000003' AND email = 'camila.duarte@exemplo.local')
     OR (name = 'Diego Martins' AND phone = '11900000004' AND email = 'diego.martins@exemplo.local')
     OR (name = 'Elena Souza' AND phone = '11900000005' AND email = 'elena.souza@exemplo.local')
     OR (name = 'Fabio Nogueira' AND phone = '11900000006' AND email = 'fabio.nogueira@exemplo.local')
);

DELETE FROM pilates_evolutions
WHERE patient_id IN (
  SELECT id FROM patients
  WHERE (name = 'Ana Beatriz Costa' AND phone = '11900000001' AND email = 'ana.costa@exemplo.local')
     OR (name = 'Bruno Henrique Lima' AND phone = '11900000002' AND email = 'bruno.lima@exemplo.local')
     OR (name = 'Camila Duarte' AND phone = '11900000003' AND email = 'camila.duarte@exemplo.local')
     OR (name = 'Diego Martins' AND phone = '11900000004' AND email = 'diego.martins@exemplo.local')
     OR (name = 'Elena Souza' AND phone = '11900000005' AND email = 'elena.souza@exemplo.local')
     OR (name = 'Fabio Nogueira' AND phone = '11900000006' AND email = 'fabio.nogueira@exemplo.local')
);

DELETE FROM evolution_notes
WHERE patient_id IN (
  SELECT id FROM patients
  WHERE (name = 'Ana Beatriz Costa' AND phone = '11900000001' AND email = 'ana.costa@exemplo.local')
     OR (name = 'Bruno Henrique Lima' AND phone = '11900000002' AND email = 'bruno.lima@exemplo.local')
     OR (name = 'Camila Duarte' AND phone = '11900000003' AND email = 'camila.duarte@exemplo.local')
     OR (name = 'Diego Martins' AND phone = '11900000004' AND email = 'diego.martins@exemplo.local')
     OR (name = 'Elena Souza' AND phone = '11900000005' AND email = 'elena.souza@exemplo.local')
     OR (name = 'Fabio Nogueira' AND phone = '11900000006' AND email = 'fabio.nogueira@exemplo.local')
);

DELETE FROM patients
WHERE (name = 'Ana Beatriz Costa' AND phone = '11900000001' AND email = 'ana.costa@exemplo.local')
   OR (name = 'Bruno Henrique Lima' AND phone = '11900000002' AND email = 'bruno.lima@exemplo.local')
   OR (name = 'Camila Duarte' AND phone = '11900000003' AND email = 'camila.duarte@exemplo.local')
   OR (name = 'Diego Martins' AND phone = '11900000004' AND email = 'diego.martins@exemplo.local')
   OR (name = 'Elena Souza' AND phone = '11900000005' AND email = 'elena.souza@exemplo.local')
   OR (name = 'Fabio Nogueira' AND phone = '11900000006' AND email = 'fabio.nogueira@exemplo.local');

COMMIT;
