import 'package:flutter/foundation.dart';
import 'package:flutter/widgets.dart';

class ReportLocalizations {
  const ReportLocalizations();

  static const LocalizationsDelegate<ReportLocalizations> delegate =
      _ReportLocalizationsDelegate();
  static const supportedLocales = [Locale('fr')];

  static ReportLocalizations of(BuildContext context) =>
      Localizations.of<ReportLocalizations>(context, ReportLocalizations)!;

  String get title => 'Siyana · Rapport hors ligne';
  String get demo => 'Démonstration G2 · données fictives';
  String get narrative => 'Intervention réalisée';
  String get save => 'Enregistrer hors ligne';
  String get retry => 'Réessayer';
  String get storageError => 'Impossible d’ouvrir le stockage local.';
  String get loading => 'Chargement du brouillon…';
  String get empty => 'Aucun brouillon local.';
  String get restored => 'Brouillon restauré · en attente';
  String get restoreError => 'Impossible de lire le brouillon.';
  String get unsaved => 'Modifications non enregistrées';
  String get saving => 'Enregistrement du brouillon…';
  String get saved => 'Brouillon enregistré · en attente';
  String get saveError => 'Enregistrement impossible.';
  String get signOut => 'Se déconnecter';
  String get unsentWarning =>
      'Des rapports restent à transmettre. Ils seront conservés sur cet appareil après la déconnexion.';
  String get signedOut => 'Déconnecté. Brouillons conservés.';
}

class _ReportLocalizationsDelegate
    extends LocalizationsDelegate<ReportLocalizations> {
  const _ReportLocalizationsDelegate();

  @override
  bool isSupported(Locale locale) =>
      ReportLocalizations.supportedLocales.contains(locale);

  @override
  Future<ReportLocalizations> load(Locale locale) =>
      SynchronousFuture(const ReportLocalizations());

  @override
  bool shouldReload(_ReportLocalizationsDelegate old) => false;
}
