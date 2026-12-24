#define SQLITE_HAS_CODEC 1
#define SQLITE_TEMP_STORE 2
#define SQLITE_THREADSAFE 2
#define SQLITE_OMIT_LOAD_EXTENSION 1
#define SQLITE_DEFAULT_FOREIGN_KEYS 0
#define SQLITE_EXTRA_INIT sqlcipher_extra_init
#define SQLITE_EXTRA_SHUTDOWN sqlcipher_extra_shutdown
#define SQLCIPHER_CRYPTO_OPENSSL
/* SRC is the amalgamation to build against, given as -DSRC=\"path/to/sqlite3.c\". */
#include SRC
#include <stdio.h>
#include <string.h>
static int cb(void *u, int n, char **v, char **c) { for (int i = 0; i < n; i++) printf("%s%s", i ? "|" : "", v[i] ? v[i] : "NULL"); printf("\n"); return 0; }
int main(int argc, char **argv) {
  sqlite3 *db; if (sqlite3_open(argv[1], &db)) { printf("open failed: %s\n", sqlite3_errmsg(db)); return 2; }
  if (argv[2][0]) sqlite3_key(db, argv[2], (int)strlen(argv[2]));
  for (int i = 3; i < argc; i++) { char *err = 0; if (sqlite3_exec(db, argv[i], cb, 0, &err)) { printf("ERR: %s\n", err); return 1; } }
  sqlite3_close(db); return 0; }
