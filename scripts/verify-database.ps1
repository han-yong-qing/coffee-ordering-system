param(
    [string]$MySql = 'mysql.exe',
    [string]$DefaultsFile = '.local/mysql-app.cnf'
)
$ErrorActionPreference = 'Stop'
Push-Location (Split-Path $PSScriptRoot -Parent)
try {
    $cases = @(
        @{ Name='Negative stock'; Sql='START TRANSACTION; UPDATE product SET stock=-1 WHERE id=1; ROLLBACK;'; Code='3819' },
        @{ Name='Duplicate enabled default spec'; Sql="START TRANSACTION; INSERT INTO product_spec(product_id,group_code,group_name,option_name,is_default) VALUES(1,'TEMPERATURE','temperature','duplicate-test',1); ROLLBACK;"; Code='1062' },
        @{ Name='Orphan cart product'; Sql="START TRANSACTION; INSERT INTO cart_item(user_id,product_id,spec_key,spec_option_ids,quantity) VALUES(2,999999,REPEAT('0',64),JSON_ARRAY(),1); ROLLBACK;"; Code='(1216|1452)' },
        @{ Name='Out of range cart quantity'; Sql="START TRANSACTION; INSERT INTO cart_item(user_id,product_id,spec_key,spec_option_ids,quantity) VALUES(2,1,REPEAT('0',64),JSON_ARRAY(),100); ROLLBACK;"; Code='3819' },
        @{ Name='Multiple default addresses'; Sql="START TRANSACTION; INSERT INTO user_address(user_id,contact_name,phone,detail_address,is_default) VALUES(2,'test','00000000000','test address 1',1); INSERT INTO user_address(user_id,contact_name,phone,detail_address,is_default) VALUES(2,'test','00000000000','test address 2',1); ROLLBACK;"; Code='1062' }
    )
    $results = foreach($case in $cases) {
        $lines = & $MySql "--defaults-extra-file=$DefaultsFile" '--batch' 'coffee_ordering' '-e' $case.Sql 2>&1
        $exitCode = $LASTEXITCODE
        $errorText = $lines -join "`n"
        if ($exitCode -eq 0 -or $errorText -notmatch "ERROR $($case.Code)") {
            throw "Database verification failed: $($case.Name)"
        }
        [pscustomobject]@{ name=$case.Name; expectedMySqlError=$case.Code; passed=$true }
    }
    $summary = & $MySql "--defaults-extra-file=$DefaultsFile" '--batch' '--skip-column-names' 'coffee_ordering' '-e' 'SELECT stock FROM product WHERE id=1; SELECT COUNT(*) FROM user_address; SELECT COUNT(*) FROM cart_item;'
    if ($LASTEXITCODE -ne 0 -or ($summary -join ',') -ne '100,0,0') {
        throw 'Constraint tests did not roll back as expected.'
    }
    $results | ConvertTo-Json
    Write-Output 'All 5 database constraint checks passed; test writes rolled back.'
} finally { Pop-Location }
