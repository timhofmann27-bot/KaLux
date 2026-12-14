/*
 * Ersatz für lib/replace/replace.h aus dem talloc-Quellpaket.
 *
 * talloc prüft mit Sambas Build-System (waf, Python) erst, was das Zielsystem
 * kann. Für Android ab API 26 stehen die Antworten fest. Deshalb reicht diese
 * kleine Datei, und build-proot.sh kann talloc.c direkt übersetzen.
 */
#pragma once

#include <errno.h>
#include <limits.h>
#include <stdarg.h>
#include <stdbool.h>
#include <stddef.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/types.h>
#include <unistd.h>

#define HAVE_CONSTRUCTOR_ATTRIBUTE 1
#define HAVE_GETAUXVAL 1
#define HAVE_INTPTR_T 1
#define HAVE_SYS_AUXV_H 1
#define HAVE_VA_COPY 1

#ifndef MIN
#define MIN(a, b) ((a) < (b) ? (a) : (b))
#endif
#ifndef MAX
#define MAX(a, b) ((a) > (b) ? (a) : (b))
#endif

/* Löscht Speicher so, dass der Compiler es nicht wegoptimiert. Bionic hat das erst später. */
static inline void *hexdeck_memset_explicit(void *dest, int c, size_t n)
{
	memset(dest, c, n);
	__asm__ volatile("" : : "r"(dest) : "memory");
	return dest;
}
#define memset_explicit hexdeck_memset_explicit
