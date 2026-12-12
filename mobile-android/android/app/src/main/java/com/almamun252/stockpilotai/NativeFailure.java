package com.almamun252.stockpilotai;

final class NativeFailure extends RuntimeException {
  final int status;

  NativeFailure(int status, String message) {
    super(message);
    this.status = status;
  }
}
