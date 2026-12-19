/*******************************************************************************
 * Copyright (C) 2003-2021, Prasanth R. Pasala, Brian E. Pangburn, & The Pangburn Group
 * All rights reserved.
 * 
 * Redistribution and use in source and binary forms, with or without
 * modification, are permitted provided that the following conditions are met:
 * 
 * 1. Redistributions of source code must retain the above copyright notice,
 *    this list of conditions and the following disclaimer.
 * 
 * 2. Redistributions in binary form must reproduce the above copyright notice,
 *    this list of conditions and the following disclaimer in the documentation
 *    and/or other materials provided with the distribution.
 * 
 * 3. Neither the name of the copyright holder nor the names of its contributors
 *    may be used to endorse or promote products derived from this software
 *    without specific prior written permission.
 * 
 * THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS"
 * AND ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE
 * IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE
 * ARE DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT HOLDER OR CONTRIBUTORS BE
 * LIABLE FOR ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR
 * CONSEQUENTIAL DAMAGES (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF
 * SUBSTITUTE GOODS OR SERVICES; LOSS OF USE, DATA, OR PROFITS; OR BUSINESS
 * INTERRUPTION) HOWEVER CAUSED AND ON ANY THEORY OF LIABILITY, WHETHER IN
 * CONTRACT, STRICT LIABILITY, OR TORT (INCLUDING NEGLIGENCE OR OTHERWISE)
 * ARISING IN ANY WAY OUT OF THE USE OF THIS SOFTWARE, EVEN IF ADVISED OF THE
 * POSSIBILITY OF SUCH DAMAGE.
 * 
 * Contributors:
 *   Prasanth R. Pasala
 *   Brian E. Pangburn
 *   Diego Gil
 *   Man "Bee" Vo
 *   Ernie R. Rael
 ******************************************************************************/
/* *****************************************************************************
 * The conditions in the above copyright notice apply to this copyright notice.
 * Additions and modifications made by Ernie R. Rael are
 * copyright (C) 2026, Ernie R. Rael. All rights reserved.
 * ****************************************************************************/

/* Schema for Apache Derby: the demo's tables and the sequences that give new
   rows their keys. The data is in the CSV files, loaded by the demo through
   JDBC; "-d derby" writes this file with INSERT scripts for the data.

   Lines starting with "-- seesaw-demo" are read by the demo:
     -- seesaw-demo nextval: SQL
         how to get the next key from a sequence; %s is the sequence name.
         Several nextval lines run in order; the last one returns the key.
     -- seesaw-demo ignore-error: SQLSTATE
         the next statement may fail with that SQLState (an object that
         doesn't exist yet), and the demo goes on.
   To run the demo on a database it doesn't know, start from the schema of
   the closest server ("-d <server>"), edit it, and use --schema=FILE.

   Derby has no DROP ... IF EXISTS, no ARRAY, and TIME without fractions.
 */

-- seesaw-demo nextval: VALUES (NEXT VALUE FOR %s)

-- seesaw-demo ignore-error: 42Y55
DROP TABLE supplier_part_data;
-- seesaw-demo ignore-error: 42Y55
DROP TABLE supplier_data;
-- seesaw-demo ignore-error: 42Y55
DROP TABLE part_data;
-- seesaw-demo ignore-error: 42Y55
DROP TABLE base_test_data;
-- seesaw-demo ignore-error: 42Y55
DROP TABLE formatted_test_data;
-- seesaw-demo ignore-error: 42Y55
DROP SEQUENCE supplier_data_seq RESTRICT;
-- seesaw-demo ignore-error: 42Y55
DROP SEQUENCE part_data_seq RESTRICT;
-- seesaw-demo ignore-error: 42Y55
DROP SEQUENCE supplier_part_data_seq RESTRICT;
-- seesaw-demo ignore-error: 42Y55
DROP SEQUENCE base_test_seq RESTRICT;
-- seesaw-demo ignore-error: 42Y55
DROP SEQUENCE formatted_test_seq RESTRICT;

CREATE SEQUENCE supplier_data_seq AS INTEGER START WITH 1000;
CREATE SEQUENCE part_data_seq AS INTEGER START WITH 1000;
CREATE SEQUENCE supplier_part_data_seq AS INTEGER START WITH 1000;
CREATE SEQUENCE base_test_seq AS INTEGER START WITH 1000;
CREATE SEQUENCE formatted_test_seq AS INTEGER START WITH 1000;

CREATE TABLE supplier_data
(
    supplier_id INTEGER NOT NULL PRIMARY KEY,
    supplier_name VARCHAR(2000),        /* long for the html datasets */
    status SMALLINT NOT NULL,
    city VARCHAR(2000),
    CONSTRAINT chk_supplier_data_status CHECK (status <= 999 AND status <> 321)
);

CREATE TABLE part_data
(
    part_id INTEGER NOT NULL PRIMARY KEY,
    part_name VARCHAR(2000),
    color_code SMALLINT,
    weight SMALLINT,
    city VARCHAR(2000)
);

CREATE TABLE supplier_part_data
(
    supplier_part_id INTEGER NOT NULL PRIMARY KEY,
    supplier_id INTEGER,
    part_id INTEGER,
    quantity SMALLINT,
    ship_date DATE,
    ship_time TIME NOT NULL,
    ordered TIMESTAMP NOT NULL,
    FOREIGN KEY (supplier_id) REFERENCES supplier_data(supplier_id),
    FOREIGN KEY (part_id) REFERENCES part_data(part_id)
);

CREATE TABLE base_test_data
(
    base_test_pk INTEGER NOT NULL PRIMARY KEY,
    ss_check_box INTEGER,
    ss_combo_box INTEGER,               /* arbitrary values 0-3 */
    ss_db_combo_box INTEGER,            /* a part_id */
    ss_image BLOB,
    ss_label VARCHAR(10000),            /* long for the html datasets */
    ss_list VARCHAR(100),               /* no ARRAY in Derby: text "1,2,3" */
    ss_list2 VARCHAR(100),              /* the same list as text */
    ss_slider INTEGER,                  /* arbitrary range 0-20 */
    ss_text_area VARCHAR(255),
    ss_text_field VARCHAR(100),
    ss_date_field_null DATE
);

CREATE TABLE formatted_test_data
(
    formatted_test_pk INTEGER NOT NULL PRIMARY KEY,
    ss_cuit_field VARCHAR(13),          /* Argentina tax ID */
    ss_currency_field DECIMAL(25,2) NOT NULL,
    ss_currency_field_null DECIMAL(25,2),
    ss_date_field DATE NOT NULL,
    ss_date_field_null DATE,
    ss_formatted_text_field VARCHAR(50),
    ss_integer_field INTEGER NOT NULL,
    ss_integer_field_null INTEGER,
    ss_numeric_field DECIMAL(20,4),
    ss_percent_field DOUBLE,
    ss_ssn_field VARCHAR(11),           /* US tax ID */
    ss_time_field TIME,
    ss_timestamp_field TIMESTAMP
);
