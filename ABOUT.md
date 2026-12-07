# About DistriCompute

DistriCompute is the Parallel and Distributed Computing (PDC) project in this repository. It is a platform for
running computational workloads **sequentially, on several threads, or across worker machines**, watching them run
live, and comparing how fast each strategy really is.

The installation and usage guide is in [README.md](README.md). This page explains what the project is, why it exists
and how its parts fit together.

## Why it exists

Parallel and distributed computing is easy to explain and hard to measure. More threads or more machines do not
always make a task faster: partitioning, communication and coordination cost time, and small problems often get
slower. DistriCompute makes those trade-offs visible. It runs the same task in different ways, measures every run,
verifies that every result is correct, and explains the differences in plain language.

## What it does

- **Runs workloads** from four categories: matrix computations, numerical methods, data processing and image
  processing.
- **Offers three execution modes**: sequential CPU, parallel CPU (threads) and distributed CPU (workers).
- **Recommends a strategy** for each task, with an estimated time and the reasons behind it.
- **Verifies every result**, so a faster run that gives a wrong answer is caught.
- **Monitors runs live**: partitions, retries, active workers and a timeline of who ran what.
- **Compares strategies**: speedup, efficiency, variation and findings in plain words.
- **Runs studies** that check how algorithms scale and whether their measured growth matches their stated complexity.
- **Produces reports** as PDF, CSV or JSON.
