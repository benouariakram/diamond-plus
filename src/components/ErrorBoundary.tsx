import React from 'react';
import { AlertTriangle, RotateCcw } from 'lucide-react';

interface ErrorBoundaryProps {
  children: React.ReactNode;
}

interface ErrorBoundaryState {
  hasError: boolean;
  errorMessage: string;
}

export class ErrorBoundary extends React.Component<ErrorBoundaryProps, ErrorBoundaryState> {
  constructor(props: ErrorBoundaryProps) {
    super(props);
    this.state = { hasError: false, errorMessage: '' };
  }

  static getDerivedStateFromError(error: Error): ErrorBoundaryState {
    return {
      hasError: true,
      errorMessage: error.message || 'Une erreur inattendue est survenue.',
    };
  }

  componentDidCatch(error: Error, info: React.ErrorInfo): void {
    console.error('Diamond+ ErrorBoundary caught error:', error, info);
  }

  handleReset = () => {
    this.setState({ hasError: false, errorMessage: '' });
  };

  render() {
    if (this.state.hasError) {
      let displayError = this.state.errorMessage;
      try {
        const parsed = JSON.parse(this.state.errorMessage);
        if (parsed && parsed.operationType) {
          displayError = `Accès Firestore refusé (${parsed.operationType} sur ${parsed.path ?? 'collection'}) : ${parsed.error}`;
        }
      } catch {
        // Keep plain error message
      }

      return (
        <div className="min-h-screen bg-[#0D1017] text-white flex items-center justify-center p-6">
          <div className="max-w-lg w-full diamond-glass diamond-gradient-border rounded-2xl p-8 space-y-5">
            <div className="flex items-center gap-3 text-[#E2AF3B]">
              <AlertTriangle className="w-6 h-6 shrink-0" />
              <h2 className="text-lg font-bold text-white">
                Interruption de la session{' '}
                <span className="text-white">Diamond</span>
                <span className="text-[#E2AF3B]">+</span>
              </h2>
            </div>
            <p className="text-sm text-[#9BA3B0] leading-relaxed break-words">
              {displayError}
            </p>
            <button
              type="button"
              onClick={this.handleReset}
              className="inline-flex items-center gap-2 px-5 py-2.5 diamond-gradient-cta text-[#0D1017] text-sm font-bold rounded-xl transition-all whitespace-nowrap cursor-pointer"
            >
              <RotateCcw className="w-4 h-4" />
              Réessayer
            </button>
          </div>
        </div>
      );
    }

    return this.props.children;
  }
}
